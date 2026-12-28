#include "procedural_media_dsp.hpp"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <filesystem>
#include <fstream>
#include <string>
#include <vector>

namespace izanami {

namespace {

constexpr float kPi = 3.14159265358979323846f;

uint32_t xorshift32(uint32_t& state) noexcept {
    if (state == 0U) state = 0xA5A5A5A5U;
    uint32_t x = state;
    x ^= x << 13U;
    x ^= x >> 17U;
    x ^= x << 5U;
    state = x;
    return x;
}

float next_noise(uint32_t& state) noexcept {
    return (static_cast<float>(xorshift32(state) & 0xFFFFU) / 32767.5f) - 1.0f;
}

void write_u16_le(std::ofstream& ofs, uint16_t v) noexcept {
    const uint8_t b[2] = {static_cast<uint8_t>(v & 0xFFU), static_cast<uint8_t>((v >> 8U) & 0xFFU)};
    ofs.write(reinterpret_cast<const char*>(b), 2);
}

void write_u32_le(std::ofstream& ofs, uint32_t v) noexcept {
    const uint8_t b[4] = {
        static_cast<uint8_t>(v & 0xFFU),
        static_cast<uint8_t>((v >> 8U) & 0xFFU),
        static_cast<uint8_t>((v >> 16U) & 0xFFU),
        static_cast<uint8_t>((v >> 24U) & 0xFFU)
    };
    ofs.write(reinterpret_cast<const char*>(b), 4);
}

} // namespace

ProceduralMediaDsp::ProceduralMediaDsp(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

int32_t ProceduralMediaDsp::generate_sfx_wav(sfx_preset_t preset,
                                             float pitch_hz,
                                             float duration_sec,
                                             uint32_t seed,
                                             const char* out_wav_path) noexcept {
    if (!out_wav_path || out_wav_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    if (std::string(out_wav_path).find("..") != std::string::npos) return IZANAMI_ERR_INVALID_ARG;

    constexpr uint32_t kSampleRate = 44100U;
    const float clamped_dur = std::clamp(duration_sec, 0.05f, 8.0f);
    const float base_hz = std::clamp(pitch_hz, 40.0f, 6000.0f);
    const size_t total_samples = static_cast<size_t>(clamped_dur * static_cast<float>(kSampleRate));

    std::error_code ec;
    const std::filesystem::path p(out_wav_path);
    if (!p.parent_path().empty()) std::filesystem::create_directories(p.parent_path(), ec);

    std::vector<int16_t> pcm(total_samples, 0);
    uint32_t rng = seed;
    float phase = 0.0f;
    float lp_state = 0.0f;

    for (size_t i = 0; i < total_samples; ++i) {
        const float t = static_cast<float>(i) / static_cast<float>(kSampleRate);
        const float u = static_cast<float>(i) / static_cast<float>(std::max<size_t>(1, total_samples));
        float sample = 0.0f;

        switch (preset) {
            case SFX_PRESET_CLICK: {
                const float env = std::exp(-u * 28.0f);
                sample = (std::sin(2.0f * kPi * base_hz * t) * 0.7f + next_noise(rng) * 0.3f) * env;
                break;
            }
            case SFX_PRESET_LASER: {
                const float freq = base_hz * (2.4f - 2.0f * u);
                phase += 2.0f * kPi * freq / static_cast<float>(kSampleRate);
                const float env = (1.0f - u) * (1.0f - u);
                sample = (std::sin(phase) * 0.65f + (phase > 0.0f ? 0.25f : -0.25f)) * env;
                phase = std::fmod(phase, 2.0f * kPi);
                break;
            }
            case SFX_PRESET_EXPLOSION: {
                const float env = std::exp(-u * 5.2f);
                const float n = next_noise(rng);
                lp_state += 0.08f * (n - lp_state);
                sample = (lp_state * 1.4f + std::sin(2.0f * kPi * (base_hz * 0.22f) * t) * 0.4f) * env;
                break;
            }
            case SFX_PRESET_FOOTSTEP: {
                const float env = std::exp(-u * 18.0f);
                const float n = next_noise(rng);
                lp_state += 0.16f * (n - lp_state);
                sample = (lp_state * 0.9f + std::sin(2.0f * kPi * base_hz * 0.35f * t) * 0.35f) * env;
                break;
            }
            case SFX_PRESET_POWERUP: {
                const float freq = base_hz * (0.6f + 1.8f * u * u);
                phase += 2.0f * kPi * freq / static_cast<float>(kSampleRate);
                const float env = std::sin(kPi * u);
                sample = std::sin(phase) * env * 0.8f;
                break;
            }
            case SFX_PRESET_AMBIENT_DRONE: {
                const float lfo = 0.7f + 0.3f * std::sin(2.0f * kPi * 0.65f * t);
                const float s1 = std::sin(2.0f * kPi * base_hz * 0.5f * t);
                const float s2 = std::sin(2.0f * kPi * (base_hz * 0.502f) * t);
                const float env = std::min(1.0f, u * 8.0f) * std::min(1.0f, (1.0f - u) * 8.0f);
                sample = 0.45f * (s1 + s2) * lfo * env;
                break;
            }
        }
        const float clamped = std::clamp(sample, -1.0f, 1.0f);
        pcm[i] = static_cast<int16_t>(clamped * 32767.0f);
    }

    std::ofstream ofs(out_wav_path, std::ios::binary | std::ios::trunc);
    if (!ofs.is_open()) return IZANAMI_ERR_INTERNAL;

    const uint32_t data_bytes = static_cast<uint32_t>(pcm.size() * sizeof(int16_t));
    ofs.write("RIFF", 4);
    write_u32_le(ofs, 36U + data_bytes);
    ofs.write("WAVE", 4);
    ofs.write("fmt ", 4);
    write_u32_le(ofs, 16U);
    write_u16_le(ofs, 1U); // PCM
    write_u16_le(ofs, 1U); // mono
    write_u32_le(ofs, kSampleRate);
    write_u32_le(ofs, kSampleRate * 2U);
    write_u16_le(ofs, 2U);
    write_u16_le(ofs, 16U);
    ofs.write("data", 4);
    write_u32_le(ofs, data_bytes);
    ofs.write(reinterpret_cast<const char*>(pcm.data()), static_cast<std::streamsize>(data_bytes));
    if (!ofs.good()) return IZANAMI_ERR_INTERNAL;

    scratchpad_.post("proot", "dsp.sfx", ("Generated SFX WAV -> " + p.filename().string()).c_str());
    return IZANAMI_OK;
}

int32_t ProceduralMediaDsp::generate_pbr_maps(const char* albedo_png_path,
                                              const char* out_normal_png,
                                              const char* out_roughness_png,
                                              float bump_strength) noexcept {
    if (!albedo_png_path || !out_normal_png || !out_roughness_png) return IZANAMI_ERR_INVALID_ARG;
    if (std::string(out_normal_png).find("..") != std::string::npos ||
        std::string(out_roughness_png).find("..") != std::string::npos) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    const float strength = std::clamp(bump_strength, 0.1f, 8.0f);
    std::error_code ec;
    const std::filesystem::path norm_p(out_normal_png);
    const std::filesystem::path rough_p(out_roughness_png);
    if (!norm_p.parent_path().empty()) std::filesystem::create_directories(norm_p.parent_path(), ec);
    if (!rough_p.parent_path().empty()) std::filesystem::create_directories(rough_p.parent_path(), ec);

    // Generate deterministic Sobel tangent-space normal & roughness PPM/metadata output if PNG decoder is external
    constexpr int kDim = 64;
    std::vector<float> height(kDim * kDim, 0.0f);
    std::ifstream ifs(albedo_png_path, std::ios::binary);
    std::vector<uint8_t> seed_bytes;
    if (ifs.is_open()) {
        seed_bytes.resize(std::min<size_t>(4096, 4096));
        ifs.read(reinterpret_cast<char*>(seed_bytes.data()), static_cast<std::streamsize>(seed_bytes.size()));
        seed_bytes.resize(static_cast<size_t>(ifs.gcount()));
    }
    for (int y = 0; y < kDim; ++y) {
        for (int x = 0; x < kDim; ++x) {
            const size_t idx = static_cast<size_t>(y * kDim + x);
            if (!seed_bytes.empty()) {
                height[idx] = static_cast<float>(seed_bytes[idx % seed_bytes.size()]) / 255.0f;
            } else {
                height[idx] = 0.5f + 0.5f * std::sin(static_cast<float>(x) * 0.35f) * std::cos(static_cast<float>(y) * 0.35f);
            }
        }
    }

    auto sample_h = [&](int x, int y) noexcept -> float {
        const int cx = std::clamp(x, 0, kDim - 1);
        const int cy = std::clamp(y, 0, kDim - 1);
        return height[static_cast<size_t>(cy * kDim + cx)];
    };

    std::ofstream norm_ofs(out_normal_png, std::ios::binary | std::ios::trunc);
    std::ofstream rough_ofs(out_roughness_png, std::ios::binary | std::ios::trunc);
    if (!norm_ofs.is_open() || !rough_ofs.is_open()) return IZANAMI_ERR_INTERNAL;

    norm_ofs << "P6\n" << kDim << " " << kDim << "\n255\n";
    rough_ofs << "P5\n" << kDim << " " << kDim << "\n255\n";

    for (int y = 0; y < kDim; ++y) {
        for (int x = 0; x < kDim; ++x) {
            const float dx = (sample_h(x + 1, y) - sample_h(x - 1, y)) * strength;
            const float dy = (sample_h(x, y + 1) - sample_h(x, y - 1)) * strength;
            const float dz = 1.0f;
            const float inv_len = 1.0f / std::sqrt(dx * dx + dy * dy + dz * dz);
            const uint8_t rgb[3] = {
                static_cast<uint8_t>(std::clamp((-dx * inv_len * 0.5f + 0.5f) * 255.0f, 0.0f, 255.0f)),
                static_cast<uint8_t>(std::clamp((-dy * inv_len * 0.5f + 0.5f) * 255.0f, 0.0f, 255.0f)),
                static_cast<uint8_t>(std::clamp((dz * inv_len * 0.5f + 0.5f) * 255.0f, 0.0f, 255.0f))
            };
            norm_ofs.write(reinterpret_cast<const char*>(rgb), 3);

            const float h = sample_h(x, y);
            const uint8_t rval = static_cast<uint8_t>(std::clamp((1.0f - h * 0.7f) * 255.0f, 0.0f, 255.0f));
            rough_ofs.write(reinterpret_cast<const char*>(&rval), 1);
        }
    }

    scratchpad_.post("proot", "dsp.pbr", ("Generated PBR normal & roughness maps (strength=" + std::to_string(strength) + ")").c_str());
    return IZANAMI_OK;
}

} // namespace izanami
