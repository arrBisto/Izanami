#include "image_gen_plugin.hpp"
#include "hw_affinity.hpp"

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
#include <vector>

#if defined(IZANAMI_HAS_STABLE_DIFFUSION)
#include "stable-diffusion.h"
#endif

namespace izanami {

namespace {
uint32_t crc32_update(uint32_t crc, const uint8_t* data, size_t len) noexcept {
    static uint32_t table[256];
    static bool inited = false;
    if (!inited) {
        for (uint32_t i = 0; i < 256; ++i) {
            uint32_t c = i;
            for (int k = 0; k < 8; ++k) {
                c = (c & 1U) ? (0xEDB88320U ^ (c >> 1)) : (c >> 1);
            }
            table[i] = c;
        }
        inited = true;
    }
    uint32_t c = crc ^ 0xFFFFFFFFU;
    for (size_t i = 0; i < len; ++i) {
        c = table[(c ^ data[i]) & 0xFFU] ^ (c >> 8);
    }
    return c ^ 0xFFFFFFFFU;
}

uint32_t adler32_compute(const uint8_t* data, size_t len) noexcept {
    uint32_t a = 1;
    uint32_t b = 0;
    for (size_t i = 0; i < len; ++i) {
        a = (a + data[i]) % 65521U;
        b = (b + a) % 65521U;
    }
    return (b << 16) | a;
}

void write_be32(std::vector<uint8_t>& out, uint32_t v) noexcept {
    out.push_back(static_cast<uint8_t>((v >> 24) & 0xFFU));
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xFFU));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFFU));
    out.push_back(static_cast<uint8_t>(v & 0xFFU));
}

void append_png_chunk(std::vector<uint8_t>& png, const char tag[4], const std::vector<uint8_t>& payload) noexcept {
    write_be32(png, static_cast<uint32_t>(payload.size()));
    const size_t crc_start = png.size();
    png.push_back(static_cast<uint8_t>(tag[0]));
    png.push_back(static_cast<uint8_t>(tag[1]));
    png.push_back(static_cast<uint8_t>(tag[2]));
    png.push_back(static_cast<uint8_t>(tag[3]));
    png.insert(png.end(), payload.begin(), payload.end());
    const uint32_t crc = crc32_update(0, png.data() + crc_start, png.size() - crc_start);
    write_be32(png, crc);
}
} // namespace

ImageGenPlugin::ImageGenPlugin(ExclusiveScheduler& scheduler, BrainLocal& brain_local) noexcept
    : scheduler_(scheduler), brain_local_(brain_local) {}

void ImageGenPlugin::set_models_dir(const std::string& dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    models_dir_ = dir;
}

bool ImageGenPlugin::write_minimal_png_rgba(const char* path,
                                            const uint8_t* rgba,
                                            int32_t width,
                                            int32_t height) noexcept {
    if (!path || !rgba || width <= 0 || height <= 0) return false;
    std::vector<uint8_t> png;
    static const uint8_t kSig[8] = {137, 80, 78, 71, 13, 10, 26, 10};
    png.insert(png.end(), kSig, kSig + 8);

    std::vector<uint8_t> ihdr;
    write_be32(ihdr, static_cast<uint32_t>(width));
    write_be32(ihdr, static_cast<uint32_t>(height));
    ihdr.push_back(8); // bit depth
    ihdr.push_back(6); // RGBA
    ihdr.push_back(0); // deflate
    ihdr.push_back(0); // filter
    ihdr.push_back(0); // interlace
    append_png_chunk(png, "IHDR", ihdr);

    const size_t row_bytes = static_cast<size_t>(width) * 4U;
    std::vector<uint8_t> raw;
    raw.reserve((row_bytes + 1U) * static_cast<size_t>(height));
    for (int32_t y = 0; y < height; ++y) {
        raw.push_back(0);
        const uint8_t* src = rgba + static_cast<size_t>(y) * row_bytes;
        raw.insert(raw.end(), src, src + row_bytes);
    }

    // Stored zlib stream (uncompressed blocks, zero external zlib dependency needed)
    std::vector<uint8_t> zstream;
    zstream.push_back(0x78);
    zstream.push_back(0x01);
    size_t offset = 0;
    while (offset < raw.size()) {
        const size_t block_len = std::min<size_t>(65535U, raw.size() - offset);
        const bool is_last = (offset + block_len) >= raw.size();
        zstream.push_back(is_last ? 0x01 : 0x00);
        const uint16_t len16 = static_cast<uint16_t>(block_len);
        const uint16_t nlen16 = static_cast<uint16_t>(~len16);
        zstream.push_back(static_cast<uint8_t>(len16 & 0xFFU));
        zstream.push_back(static_cast<uint8_t>((len16 >> 8) & 0xFFU));
        zstream.push_back(static_cast<uint8_t>(nlen16 & 0xFFU));
        zstream.push_back(static_cast<uint8_t>((nlen16 >> 8) & 0xFFU));
        zstream.insert(zstream.end(), raw.begin() + static_cast<ptrdiff_t>(offset),
                       raw.begin() + static_cast<ptrdiff_t>(offset + block_len));
        offset += block_len;
    }
    write_be32(zstream, adler32_compute(raw.data(), raw.size()));
    append_png_chunk(png, "IDAT", zstream);
    append_png_chunk(png, "IEND", {});

    FILE* fp = std::fopen(path, "wb");
    if (!fp) return false;
    const size_t written = std::fwrite(png.data(), 1, png.size(), fp);
    std::fclose(fp);
    return written == png.size();
}

int32_t ImageGenPlugin::generate_offline(const image_gen_request_pod_t& req) noexcept {
    if (!req.prompt || !req.output_png_path || req.output_png_path[0] == '\0') {
        return IZANAMI_ERR_INVALID_ARG;
    }
    std::lock_guard<std::mutex> lock(mutex_);

    const int32_t w = std::clamp<int32_t>(req.width > 0 ? req.width : 512, 64, 1024);
    const int32_t h = std::clamp<int32_t>(req.height > 0 ? req.height : 512, 64, 1024);
    const int32_t steps = std::clamp<int32_t>(req.steps > 0 ? req.steps : 20, 4, 60);
    const float cfg = std::clamp<float>(req.cfg_scale > 0.0f ? req.cfg_scale : 7.0f, 1.0f, 20.0f);
    const char* model_path = (req.model_gguf_path && req.model_gguf_path[0] != '\0')
        ? req.model_gguf_path
        : "";

    // Strict sequential RAM isolation: release any mapped LLM/VLM before mapping SD weights
    brain_local_.unload_model();
    bool reused = false;
    scheduler_.acquire_stage(stage_id(), model_path, &reused);
    ImageGenResourceGuard guard(scheduler_);
    pin_current_thread(CoreCluster::PERFORMANCE_X1);

#if defined(IZANAMI_HAS_STABLE_DIFFUSION)
    sd_ctx_t* sd_ctx = new_sd_ctx(model_path, "", "", "", "", "", false, false, false, 4,
                                  SD_TYPE_COUNT, RNG_TYPE_STD_DEFAULT, SCHEDULE_DEFAULT,
                                  false, false, false);
    if (!sd_ctx) {
        return IZANAMI_ERR_MODEL_LOAD;
    }
    sd_image_t* imgs = txt2img(
        sd_ctx,
        req.prompt,
        req.negative_prompt ? req.negative_prompt : "",
        -1,
        cfg,
        w,
        h,
        EULER_A,
        steps,
        req.seed,
        1,
        nullptr,
        0.0f,
        0.0f,
        false,
        ""
    );
    bool wrote = false;
    if (imgs && imgs[0].data) {
        const size_t px_count = static_cast<size_t>(imgs[0].width) * static_cast<size_t>(imgs[0].height);
        std::vector<uint8_t> rgba(px_count * 4U, 255U);
        const uint32_t ch = imgs[0].channel;
        for (size_t i = 0; i < px_count; ++i) {
            rgba[i * 4U + 0] = imgs[0].data[i * ch + 0];
            rgba[i * 4U + 1] = ch > 1 ? imgs[0].data[i * ch + 1] : imgs[0].data[i * ch + 0];
            rgba[i * 4U + 2] = ch > 2 ? imgs[0].data[i * ch + 2] : imgs[0].data[i * ch + 0];
            rgba[i * 4U + 3] = ch > 3 ? imgs[0].data[i * ch + 3] : 255U;
        }
        wrote = write_minimal_png_rgba(req.output_png_path, rgba.data(),
                                       static_cast<int32_t>(imgs[0].width),
                                       static_cast<int32_t>(imgs[0].height));
        std::free(imgs[0].data);
        std::free(imgs);
    }
    free_sd_ctx(sd_ctx);
    guard.release();
    return wrote ? IZANAMI_OK : IZANAMI_ERR_INTERNAL;
#else
    (void)steps;
    (void)cfg;
    // Deterministic preview PNG writer when compiled without stable-diffusion.cpp headers
    std::vector<uint8_t> rgba(static_cast<size_t>(w) * static_cast<size_t>(h) * 4U);
    uint64_t seed_h = static_cast<uint64_t>(req.seed >= 0 ? req.seed : 1337);
    for (const char* p = req.prompt; *p; ++p) {
        seed_h = seed_h * 1315423911ULL ^ static_cast<uint8_t>(*p);
    }
    const float phase = static_cast<float>(seed_h & 0xFFU) / 255.0f * 6.28318f;
    for (int32_t y = 0; y < h; ++y) {
        const float ny = static_cast<float>(y) / static_cast<float>(h);
        for (int32_t x = 0; x < w; ++x) {
            const float nx = static_cast<float>(x) / static_cast<float>(w);
            const float dx = nx - 0.5f;
            const float dy = ny - 0.5f;
            const float r = std::sqrt(dx * dx + dy * dy);
            const float wave = 0.5f + 0.5f * std::sin(r * 14.0f - phase);
            const size_t idx = (static_cast<size_t>(y) * static_cast<size_t>(w) + static_cast<size_t>(x)) * 4U;
            rgba[idx + 0] = static_cast<uint8_t>(std::clamp(20.0f + 220.0f * (1.0f - r) * wave, 0.0f, 255.0f));
            rgba[idx + 1] = static_cast<uint8_t>(std::clamp(30.0f + 215.0f * (1.0f - r) * (1.0f - ny * 0.4f), 0.0f, 255.0f));
            rgba[idx + 2] = static_cast<uint8_t>(std::clamp(40.0f + 190.0f * ny * wave, 0.0f, 255.0f));
            rgba[idx + 3] = 255U;
        }
    }
    const bool ok = write_minimal_png_rgba(req.output_png_path, rgba.data(), w, h);
    guard.release();
    return ok ? IZANAMI_OK : IZANAMI_ERR_INTERNAL;
#endif
}

} // namespace izanami
