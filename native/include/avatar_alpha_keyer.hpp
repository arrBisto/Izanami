#pragma once
#include "izanami_c_abi.h"
#include <cstdint>
#include <mutex>
#include <string>

namespace izanami {

class AvatarAlphaKeyer {
public:
    AvatarAlphaKeyer() noexcept;

    void set_workspace_dir(const std::string& workspace_dir) noexcept;

    // 4-corner border-seeded BFS flood-fill removing neutral gray/white checkerboard squares
    static int32_t key_checkerboard_rgba(uint8_t* rgba_pixels,
                                         int32_t width,
                                         int32_t height,
                                         int32_t stride) noexcept;

    int32_t set_mode(avatar_display_mode_t mode) noexcept;
    avatar_display_mode_t get_mode() const noexcept;

    int32_t set_anchors(avatar_display_mode_t mode, const avatar_anchor_pod_t& anchors) noexcept;
    int32_t get_anchors(avatar_display_mode_t mode, avatar_anchor_pod_t* out_anchors) const noexcept;

private:
    void load_anchors() noexcept;
    void save_anchors() const noexcept;

    mutable std::mutex mutex_;
    std::string anchors_file_;
    avatar_display_mode_t mode_ = AVATAR_MODE_ORB;
    avatar_anchor_pod_t anchors_[3]{};
};

} // namespace izanami
