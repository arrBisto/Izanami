#include "lipsync_analyzer.hpp"

#include <algorithm>
#include <cmath>

namespace izanami {

LipSyncAnalyzer::LipSyncAnalyzer(SoulMatrix& soul) noexcept : soul_(soul) {}

void LipSyncAnalyzer::set_morph_callback(on_avatar_morph_fn cb) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_morph_ = cb;
}

void LipSyncAnalyzer::set_thinking(bool thinking) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    thinking_ = thinking;
}

avatar_morph_pod_t LipSyncAnalyzer::analyze_chunk(const int16_t* pcm_samples,
                                                  size_t sample_count,
                                                  int32_t sample_rate_hz) noexcept {
    (void)sample_rate_hz;
    double sum_sq = 0.0;
    double low_diff = 0.0;
    double high_diff = 0.0;

    if (pcm_samples && sample_count > 1) {
        for (size_t i = 0; i < sample_count; ++i) {
            const double s = static_cast<double>(pcm_samples[i]) / 32768.0;
            sum_sq += s * s;
            if (i > 0) {
                const double prev = static_cast<double>(pcm_samples[i - 1]) / 32768.0;
                const double d = std::abs(s - prev);
                high_diff += d;
                low_diff += std::abs(s + prev) * 0.5;
            }
        }
    }

    const float rms = sample_count > 0 ? static_cast<float>(std::sqrt(sum_sq / static_cast<double>(sample_count))) : 0.0f;
    const float target_jaw = std::clamp(rms * 4.5f, 0.0f, 1.0f);
    const float ratio_denom = static_cast<float>(low_diff + high_diff + 1e-6);
    const float target_wide = std::clamp(static_cast<float>(high_diff) / ratio_denom * 1.9f, 0.0f, 1.0f) * target_jaw;
    const float target_round = std::clamp(static_cast<float>(low_diff) / ratio_denom * 1.25f, 0.0f, 1.0f) * target_jaw;

    const auto s = soul_.get_current();
    avatar_morph_pod_t morph{};
    on_avatar_morph_fn cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        // 8ms fast attack, 45ms smooth release on 16ms cadence
        jaw_env_ = (target_jaw > jaw_env_) ? (jaw_env_ * 0.30f + target_jaw * 0.70f)
                                           : (jaw_env_ * 0.72f + target_jaw * 0.28f);
        wide_env_ = wide_env_ * 0.55f + target_wide * 0.45f;
        round_env_ = round_env_ * 0.55f + target_round * 0.45f;

        morph.jaw_open = std::clamp(jaw_env_, 0.0f, 1.0f);
        morph.mouth_wide = std::clamp(wide_env_, 0.0f, 1.0f);
        morph.lip_round = std::clamp(round_env_, 0.0f, 1.0f);
        morph.brow_tilt = std::clamp(s.valence * 0.55f - s.intensity * 0.55f - s.edge * 0.25f, -1.0f, 1.0f);
        morph.eye_glow = std::clamp(0.42f + morph.jaw_open * 0.55f + (thinking_ ? 0.2f : 0.0f), 0.2f, 1.0f);
        cb = on_morph_;
    }

    if (cb) cb(&morph);
    return morph;
}

void LipSyncAnalyzer::tick_idle(uint64_t now_ms) noexcept {
    const auto s = soul_.get_current();
    avatar_morph_pod_t morph{};
    on_avatar_morph_fn cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        jaw_env_ *= 0.80f;
        wide_env_ *= 0.80f;
        round_env_ *= 0.80f;
        float glow = thinking_ ? 0.85f : (0.35f + 0.12f * std::sin(static_cast<float>(now_ms) * 0.004f));
        if (now_ms >= next_blink_ms_) {
            if (now_ms < next_blink_ms_ + 130) {
                glow = 0.08f; // Periodic organic blink
            } else {
                next_blink_ms_ = now_ms + 3200 + (now_ms % 1600);
            }
        }
        morph.jaw_open = jaw_env_;
        morph.mouth_wide = wide_env_;
        morph.lip_round = round_env_;
        morph.brow_tilt = std::clamp(s.valence * 0.55f - s.intensity * 0.55f - s.edge * 0.25f, -1.0f, 1.0f);
        morph.eye_glow = std::clamp(glow, 0.05f, 1.0f);
        cb = on_morph_;
    }
    if (cb) cb(&morph);
}

} // namespace izanami
