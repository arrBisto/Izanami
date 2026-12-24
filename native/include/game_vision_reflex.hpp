#pragma once
#include "exclusive_scheduler.hpp"
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct MacroStep {
    float norm_x = 0.0f;
    float norm_y = 0.0f;
    int32_t delay_ms = 120;
};

class GameVisionReflex {
public:
    explicit GameVisionReflex(ExclusiveScheduler& scheduler) noexcept;

    void set_workspace_dir(const std::string& workspace_dir) noexcept;
    void set_action_callback(on_dispatch_action_fn cb) noexcept;

    int32_t push_rgba_frame(const uint8_t* rgba_ptr,
                            int32_t width,
                            int32_t height,
                            int32_t stride,
                            bool force_vlm) noexcept;

    int32_t record_macro_step(float norm_x, float norm_y, int32_t delay_ms) noexcept;
    int32_t save_macro(const char* macro_name) noexcept;
    int32_t replay_macro(const char* macro_name, float jitter_radius_px) noexcept;

    float last_delta_pct() const noexcept;

private:
    ExclusiveScheduler& scheduler_;
    on_dispatch_action_fn on_action_ = nullptr;
    mutable std::mutex mutex_;
    std::string macros_dir_;
    std::vector<uint8_t> prev_luma_448_;
    float last_delta_pct_ = 0.0f;
    std::vector<MacroStep> recorded_steps_;
};

} // namespace izanami
