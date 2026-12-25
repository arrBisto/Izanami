#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct HudRoiBoxRecord {
    uint32_t roi_id = 0;
    float norm_x = 0.0f;
    float norm_y = 0.0f;
    float norm_w = 0.1f;
    float norm_h = 0.1f;
    std::string watch_label;
};

class GameRoiTelemetry {
public:
    explicit GameRoiTelemetry(SwarmScratchPad& scratchpad) noexcept;
    ~GameRoiTelemetry() noexcept = default;

    GameRoiTelemetry(const GameRoiTelemetry&) = delete;
    GameRoiTelemetry& operator=(const GameRoiTelemetry&) = delete;

    int32_t set_roi_boxes(const hud_roi_box_pod_t* boxes, size_t count) noexcept;
    int32_t get_thermal_and_fps(float* out_soc_temp_c, float* out_current_fps) const noexcept;
    int32_t on_airtrigger_event(int32_t trigger_side, bool is_pressed) noexcept;
    void record_frame_timestamp() noexcept;

private:
    static float read_soc_thermal_celsius() noexcept;

    SwarmScratchPad& scratchpad_;
    mutable std::mutex mutex_;
    std::vector<HudRoiBoxRecord> roi_boxes_;
    std::atomic<uint64_t> last_frame_ns_{0};
    std::atomic<float> smoothed_fps_{60.0f};
    std::atomic<bool> left_trigger_pressed_{false};
    std::atomic<bool> right_trigger_pressed_{false};
};

} // namespace izanami
