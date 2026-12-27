#include "game_vision_reflex.hpp"

#include <algorithm>
#include <cmath>
#include <fstream>
#include <random>
#include <utility>

namespace izanami {

GameVisionReflex::GameVisionReflex(ExclusiveScheduler& scheduler) noexcept : scheduler_(scheduler) {}

void GameVisionReflex::set_workspace_dir(const std::string& workspace_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    macros_dir_ = workspace_dir + "/macros";
}

void GameVisionReflex::set_action_callback(on_dispatch_action_fn cb) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_action_ = cb;
}

int32_t GameVisionReflex::push_rgba_frame(const uint8_t* rgba_ptr,
                                          int32_t width,
                                          int32_t height,
                                          int32_t stride,
                                          bool force_vlm) noexcept {
    if (!rgba_ptr || width <= 0 || height <= 0 || stride < width * 4) return IZANAMI_ERR_INVALID_ARG;
    constexpr int32_t kDim = 448;
    std::vector<uint8_t> cur(static_cast<size_t>(kDim * kDim));

    for (int32_t y = 0; y < kDim; ++y) {
        const int32_t sy = (y * height) / kDim;
        const uint8_t* row = rgba_ptr + static_cast<size_t>(sy) * static_cast<size_t>(stride);
        for (int32_t x = 0; x < kDim; ++x) {
            const int32_t sx = (x * width) / kDim;
            const uint8_t* p = row + static_cast<size_t>(sx) * 4;
            cur[static_cast<size_t>(y * kDim + x)] =
                static_cast<uint8_t>((p[0] * 77 + p[1] * 150 + p[2] * 29) >> 8);
        }
    }

    float delta_pct = 100.0f;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (prev_luma_448_.size() == cur.size()) {
            size_t changed = 0;
            for (size_t i = 0; i < cur.size(); ++i) {
                if (std::abs(static_cast<int>(cur[i]) - static_cast<int>(prev_luma_448_[i])) > 14) {
                    ++changed;
                }
            }
            delta_pct = (100.0f * static_cast<float>(changed)) / static_cast<float>(cur.size());
        }
        prev_luma_448_ = std::move(cur);
        last_delta_pct_ = delta_pct;
    }

    if (delta_pct < 2.0f && !force_vlm) {
        return IZANAMI_OK; // Skip mmproj encoding to keep 144Hz games smooth
    }

    bool reused = false;
    scheduler_.acquire_stage("gamelab.vlm", "mmproj-active", &reused);
    return IZANAMI_OK;
}

int32_t GameVisionReflex::record_macro_step(float norm_x, float norm_y, int32_t delay_ms) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    MacroStep s;
    s.norm_x = std::clamp(norm_x, 0.0f, 1.0f);
    s.norm_y = std::clamp(norm_y, 0.0f, 1.0f);
    s.delay_ms = std::clamp(delay_ms, 16, 10000);
    recorded_steps_.push_back(s);
    return IZANAMI_OK;
}

int32_t GameVisionReflex::save_macro(const char* macro_name) noexcept {
    if (!macro_name || macros_dir_.empty()) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::ofstream ofs(macros_dir_ + "/" + macro_name + ".bin", std::ios::binary | std::ios::trunc);
    if (!ofs) return IZANAMI_ERR_INTERNAL;
    const uint32_t count = static_cast<uint32_t>(recorded_steps_.size());
    ofs.write(reinterpret_cast<const char*>(&count), sizeof(count));
    ofs.write(reinterpret_cast<const char*>(recorded_steps_.data()),
              static_cast<std::streamsize>(count * sizeof(MacroStep)));
    return IZANAMI_OK;
}

int32_t GameVisionReflex::replay_macro(const char* macro_name, float jitter_radius_px) noexcept {
    (void)macro_name;
    on_dispatch_action_fn cb = nullptr;
    std::vector<MacroStep> steps;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        cb = on_action_;
        steps = recorded_steps_;
    }
    if (!cb || steps.empty()) return IZANAMI_OK;

    std::mt19937 rng(1337u);
    std::normal_distribution<float> jitter(0.0f, std::max(0.0f, jitter_radius_px) * 0.5f);
    for (const auto& s : steps) {
        agent_action_pod_t act{};
        act.type = ACTION_TAP;
        act.x1 = s.norm_x * 1080.0f + jitter(rng);
        act.y1 = s.norm_y * 2448.0f + jitter(rng);
        act.duration_ms = 48;
        cb(&act);
    }
    return IZANAMI_OK;
}

float GameVisionReflex::last_delta_pct() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return last_delta_pct_;
}

} // namespace izanami
