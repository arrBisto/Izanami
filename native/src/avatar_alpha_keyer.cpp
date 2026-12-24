#include "avatar_alpha_keyer.hpp"

#include <algorithm>
#include <cstdint>
#include <fstream>
#include <queue>
#include <vector>

namespace izanami {

namespace {
inline bool is_checkerboard_bg_pixel(const uint8_t* p) noexcept {
    const int r = p[0];
    const int g = p[1];
    const int b = p[2];
    const int max_c = std::max({r, g, b});
    const int min_c = std::min({r, g, b});
    const int lum = (r * 77 + g * 150 + b * 29) >> 8;
    return (max_c - min_c) < 18 && lum >= 175;
}
} // namespace

AvatarAlphaKeyer::AvatarAlphaKeyer() noexcept {
    // Default calibrated anchors for attached Izanami bust & full-body sprites
    anchors_[AVATAR_MODE_ORB] = {0.38f, 0.45f, 0.62f, 0.45f, 0.50f, 0.62f, 0.24f};
    anchors_[AVATAR_MODE_BUST] = {0.41f, 0.355f, 0.56f, 0.355f, 0.48f, 0.495f, 0.11f};
    anchors_[AVATAR_MODE_FULL_BODY] = {0.46f, 0.145f, 0.515f, 0.145f, 0.485f, 0.175f, 0.045f};
}

void AvatarAlphaKeyer::set_workspace_dir(const std::string& workspace_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    anchors_file_ = workspace_dir + "/avatar_anchors.bin";
    load_anchors();
}

int32_t AvatarAlphaKeyer::key_checkerboard_rgba(uint8_t* rgba_pixels,
                                                int32_t width,
                                                int32_t height,
                                                int32_t stride) noexcept {
    if (!rgba_pixels || width <= 2 || height <= 2 || stride < width * 4) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    const size_t total = static_cast<size_t>(width) * static_cast<size_t>(height);
    std::vector<uint8_t> visited(total, 0);
    std::queue<int32_t> q;

    auto try_push = [&](int32_t x, int32_t y) {
        if (x < 0 || x >= width || y < 0 || y >= height) return;
        const size_t idx = static_cast<size_t>(y) * static_cast<size_t>(width) + static_cast<size_t>(x);
        if (visited[idx]) return;
        uint8_t* p = rgba_pixels + static_cast<size_t>(y) * static_cast<size_t>(stride) + static_cast<size_t>(x) * 4;
        if (is_checkerboard_bg_pixel(p)) {
            visited[idx] = 1;
            q.push(static_cast<int32_t>(idx));
        }
    };

    // 4-border seed scan
    for (int32_t x = 0; x < width; ++x) {
        try_push(x, 0);
        try_push(x, height - 1);
    }
    for (int32_t y = 0; y < height; ++y) {
        try_push(0, y);
        try_push(width - 1, y);
    }

    while (!q.empty()) {
        const int32_t cur = q.front();
        q.pop();
        const int32_t y = cur / width;
        const int32_t x = cur % width;
        uint8_t* p = rgba_pixels + static_cast<size_t>(y) * static_cast<size_t>(stride) + static_cast<size_t>(x) * 4;
        p[3] = 0x00;

        try_push(x - 1, y);
        try_push(x + 1, y);
        try_push(x, y - 1);
        try_push(x, y + 1);
    }

    // 1-pixel anti-aliased edge feathering
    for (int32_t y = 1; y < height - 1; ++y) {
        for (int32_t x = 1; x < width - 1; ++x) {
            const size_t idx = static_cast<size_t>(y) * static_cast<size_t>(width) + static_cast<size_t>(x);
            if (visited[idx]) continue;
            const bool touches_bg = visited[idx - 1] || visited[idx + 1] ||
                                    visited[idx - static_cast<size_t>(width)] ||
                                    visited[idx + static_cast<size_t>(width)];
            if (touches_bg) {
                uint8_t* p = rgba_pixels + static_cast<size_t>(y) * static_cast<size_t>(stride) + static_cast<size_t>(x) * 4;
                p[3] = static_cast<uint8_t>(std::min<int>(p[3], 176));
            }
        }
    }
    return IZANAMI_OK;
}

int32_t AvatarAlphaKeyer::set_mode(avatar_display_mode_t mode) noexcept {
    if (mode < AVATAR_MODE_ORB || mode > AVATAR_MODE_FULL_BODY) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    mode_ = mode;
    return IZANAMI_OK;
}

avatar_display_mode_t AvatarAlphaKeyer::get_mode() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return mode_;
}

int32_t AvatarAlphaKeyer::set_anchors(avatar_display_mode_t mode, const avatar_anchor_pod_t& anchors) noexcept {
    if (mode < AVATAR_MODE_ORB || mode > AVATAR_MODE_FULL_BODY) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    anchors_[mode] = anchors;
    save_anchors();
    return IZANAMI_OK;
}

int32_t AvatarAlphaKeyer::get_anchors(avatar_display_mode_t mode, avatar_anchor_pod_t* out_anchors) const noexcept {
    if (!out_anchors || mode < AVATAR_MODE_ORB || mode > AVATAR_MODE_FULL_BODY) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    *out_anchors = anchors_[mode];
    return IZANAMI_OK;
}

void AvatarAlphaKeyer::load_anchors() noexcept {
    if (anchors_file_.empty()) return;
    std::ifstream ifs(anchors_file_, std::ios::binary);
    if (!ifs) return;
    ifs.read(reinterpret_cast<char*>(anchors_), sizeof(anchors_));
}

void AvatarAlphaKeyer::save_anchors() const noexcept {
    if (anchors_file_.empty()) return;
    std::ofstream ofs(anchors_file_, std::ios::binary | std::ios::trunc);
    if (!ofs) return;
    ofs.write(reinterpret_cast<const char*>(anchors_), sizeof(anchors_));
}

} // namespace izanami
