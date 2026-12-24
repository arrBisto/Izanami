#pragma once
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <vector>

namespace izanami {

struct StrokePoint {
    float x = 0.0f;
    float y = 0.0f;
};

class VectorStrokeEngine {
public:
    VectorStrokeEngine() noexcept = default;
    ~VectorStrokeEngine() noexcept = default;

    VectorStrokeEngine(const VectorStrokeEngine&) = delete;
    VectorStrokeEngine& operator=(const VectorStrokeEngine&) = delete;

    void set_action_callback(on_dispatch_action_fn cb) noexcept;
    void set_canvas_bounds(float left, float top, float width, float height) noexcept;

    // Smooths normalized (0..1) polyline coordinates with Catmull-Rom spline interpolation
    static std::vector<StrokePoint> smooth_catmull_rom(const float* xs,
                                                       const float* ys,
                                                       size_t point_count,
                                                       int32_t subdivisions_per_seg = 4) noexcept;

    int32_t dispatch_strokes(const vector_stroke_pod_t* strokes, size_t stroke_count) noexcept;

private:
    mutable std::mutex mutex_;
    on_dispatch_action_fn on_action_ = nullptr;
    float canvas_left_ = 0.0f;
    float canvas_top_ = 0.0f;
    float canvas_width_ = 1080.0f;
    float canvas_height_ = 2400.0f;
};

} // namespace izanami
