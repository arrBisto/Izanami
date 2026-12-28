#include "game_roi_telemetry.hpp"

#include <algorithm>
#include <chrono>
#include <fstream>
#include <string>
#include <utility>

namespace izanami {

GameRoiTelemetry::GameRoiTelemetry(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

int32_t GameRoiTelemetry::set_roi_boxes(const hud_roi_box_pod_t* boxes, size_t count) noexcept {
    if (!boxes && count > 0) return IZANAMI_ERR_INVALID_ARG;
    const size_t clamped = std::min<size_t>(count, 16U);

    std::lock_guard<std::mutex> lock(mutex_);
    roi_boxes_.clear();
    roi_boxes_.reserve(clamped);
    for (size_t i = 0; i < clamped; ++i) {
        HudRoiBoxRecord rec;
        rec.roi_id = boxes[i].roi_id;
        rec.norm_x = std::clamp(boxes[i].norm_x, 0.0f, 1.0f);
        rec.norm_y = std::clamp(boxes[i].norm_y, 0.0f, 1.0f);
        rec.norm_w = std::clamp(boxes[i].norm_w, 0.02f, 1.0f);
        rec.norm_h = std::clamp(boxes[i].norm_h, 0.02f, 1.0f);
        rec.watch_label = boxes[i].watch_label ? boxes[i].watch_label : "roi";
        roi_boxes_.push_back(std::move(rec));
    }
    scratchpad_.post("vision", "game.roi", ("Updated " + std::to_string(roi_boxes_.size()) + " HUD ROI watch boxes.").c_str());
    return IZANAMI_OK;
}

float GameRoiTelemetry::read_soc_thermal_celsius() noexcept {
#if defined(__linux__) || defined(__ANDROID__)
    for (int zone = 0; zone < 12; ++zone) {
        const std::string path = "/sys/class/thermal/thermal_zone" + std::to_string(zone) + "/temp";
        std::ifstream ifs(path);
        if (!ifs.is_open()) continue;
        long raw = 0;
        ifs >> raw;
        if (raw > 1000 && raw < 120000) {
            return static_cast<float>(raw) / 1000.0f;
        }
        if (raw >= 20 && raw <= 115) {
            return static_cast<float>(raw);
        }
    }
#endif
    return 0.0f; // Graceful fallback when thermal sysfs is restricted by SELinux
}

void GameRoiTelemetry::record_frame_timestamp() noexcept {
    const uint64_t now_ns = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count());
    const uint64_t prev_ns = last_frame_ns_.exchange(now_ns, std::memory_order_acq_rel);
    if (prev_ns > 0 && now_ns > prev_ns) {
        const double dt_sec = static_cast<double>(now_ns - prev_ns) / 1e9;
        if (dt_sec >= 0.002 && dt_sec <= 1.0) {
            const float inst_fps = static_cast<float>(1.0 / dt_sec);
            const float prev = smoothed_fps_.load(std::memory_order_relaxed);
            smoothed_fps_.store(prev * 0.85f + inst_fps * 0.15f, std::memory_order_relaxed);
        }
    }
}

int32_t GameRoiTelemetry::get_thermal_and_fps(float* out_soc_temp_c, float* out_current_fps) const noexcept {
    if (!out_soc_temp_c || !out_current_fps) return IZANAMI_ERR_INVALID_ARG;
    *out_soc_temp_c = read_soc_thermal_celsius();
    *out_current_fps = smoothed_fps_.load(std::memory_order_relaxed);
    return IZANAMI_OK;
}

int32_t GameRoiTelemetry::on_airtrigger_event(int32_t trigger_side, bool is_pressed) noexcept {
    if (trigger_side == 0) {
        left_trigger_pressed_.store(is_pressed, std::memory_order_release);
    } else if (trigger_side == 1) {
        right_trigger_pressed_.store(is_pressed, std::memory_order_release);
    } else {
        return IZANAMI_ERR_INVALID_ARG;
    }
    scratchpad_.post("vision", "hw.airtrigger",
                     (std::string(trigger_side == 0 ? "LEFT" : "RIGHT") +
                      (is_pressed ? " DOWN" : " UP")).c_str());
    return IZANAMI_OK;
}

} // namespace izanami
