#include "vector_stroke_engine.hpp"

#include <algorithm>
#include <cstdio>
#include <string>

namespace izanami {

void VectorStrokeEngine::set_action_callback(on_dispatch_action_fn cb) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_action_ = cb;
}

void VectorStrokeEngine::set_canvas_bounds(float left, float top, float width, float height) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    canvas_left_ = left;
    canvas_top_ = top;
    canvas_width_ = std::max(1.0f, width);
    canvas_height_ = std::max(1.0f, height);
}

std::vector<StrokePoint> VectorStrokeEngine::smooth_catmull_rom(const float* xs,
                                                                const float* ys,
                                                                size_t point_count,
                                                                int32_t subdivisions_per_seg) noexcept {
    std::vector<StrokePoint> out;
    if (!xs || !ys || point_count == 0) return out;
    if (point_count <= 2) {
        out.reserve(point_count);
        for (size_t i = 0; i < point_count; ++i) {
            out.push_back({std::clamp(xs[i], 0.0f, 1.0f), std::clamp(ys[i], 0.0f, 1.0f)});
        }
        return out;
    }

    const int32_t subs = std::clamp<int32_t>(subdivisions_per_seg, 1, 16);
    out.reserve((point_count - 1) * static_cast<size_t>(subs) + 1);

    auto get_pt = [&](int64_t idx) -> StrokePoint {
        const size_t clamped = static_cast<size_t>(std::clamp<int64_t>(idx, 0, static_cast<int64_t>(point_count - 1)));
        return {std::clamp(xs[clamped], 0.0f, 1.0f), std::clamp(ys[clamped], 0.0f, 1.0f)};
    };

    for (size_t i = 0; i + 1 < point_count; ++i) {
        const StrokePoint p0 = get_pt(static_cast<int64_t>(i) - 1);
        const StrokePoint p1 = get_pt(static_cast<int64_t>(i));
        const StrokePoint p2 = get_pt(static_cast<int64_t>(i) + 1);
        const StrokePoint p3 = get_pt(static_cast<int64_t>(i) + 2);

        for (int32_t s = 0; s < subs; ++s) {
            const float t = static_cast<float>(s) / static_cast<float>(subs);
            const float t2 = t * t;
            const float t3 = t2 * t;
            const float x = 0.5f * ((2.0f * p1.x) +
                                    (-p0.x + p2.x) * t +
                                    (2.0f * p0.x - 5.0f * p1.x + 4.0f * p2.x - p3.x) * t2 +
                                    (-p0.x + 3.0f * p1.x - 3.0f * p2.x + p3.x) * t3);
            const float y = 0.5f * ((2.0f * p1.y) +
                                    (-p0.y + p2.y) * t +
                                    (2.0f * p0.y - 5.0f * p1.y + 4.0f * p2.y - p3.y) * t2 +
                                    (-p0.y + 3.0f * p1.y - 3.0f * p2.y + p3.y) * t3);
            out.push_back({std::clamp(x, 0.0f, 1.0f), std::clamp(y, 0.0f, 1.0f)});
        }
    }
    out.push_back(get_pt(static_cast<int64_t>(point_count - 1)));
    return out;
}

int32_t VectorStrokeEngine::dispatch_strokes(const vector_stroke_pod_t* strokes, size_t stroke_count) noexcept {
    if (!strokes || stroke_count == 0) return IZANAMI_ERR_INVALID_ARG;

    on_dispatch_action_fn cb = nullptr;
    float left = 0.0f, top = 0.0f, w = 1080.0f, h = 2400.0f;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        cb = on_action_;
        left = canvas_left_;
        top = canvas_top_;
        w = canvas_width_;
        h = canvas_height_;
    }

    for (size_t i = 0; i < stroke_count; ++i) {
        const auto& st = strokes[i];
        if (!st.xs || !st.ys || st.point_count < 2) continue;
        const auto smoothed = smooth_catmull_rom(st.xs, st.ys, st.point_count, 4);
        if (smoothed.size() < 2) continue;

        // Serialize scaled polyline as compact JSON array in text_payload for ACTION_STROKE_PATH
        std::string payload = "[";
        char buf[64];
        for (size_t k = 0; k < smoothed.size(); ++k) {
            if (k > 0) payload.push_back(',');
            const float px = left + smoothed[k].x * w;
            const float py = top + smoothed[k].y * h;
            std::snprintf(buf, sizeof(buf), "[%.1f,%.1f]", px, py);
            payload += buf;
        }
        payload.push_back(']');

        if (cb) {
            agent_action_pod_t action{};
            action.type = ACTION_STROKE_PATH;
            action.x1 = left + smoothed.front().x * w;
            action.y1 = top + smoothed.front().y * h;
            action.x2 = left + smoothed.back().x * w;
            action.y2 = top + smoothed.back().y * h;
            action.duration_ms = std::clamp<int32_t>(st.stroke_duration_ms > 0 ? st.stroke_duration_ms : 280, 40, 5000);
            action.text_payload = payload.c_str();
            cb(&action);
        }
    }
    return IZANAMI_OK;
}

} // namespace izanami
