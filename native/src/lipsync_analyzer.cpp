#include "lipsync_analyzer.hpp"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstring>

namespace izanami {

namespace {
constexpr float kTwoPi = 6.283185307f;

float one_pole_coeff(float cutoff_hz, float sample_rate_hz) noexcept {
    if (sample_rate_hz <= 0.0f) return 0.1f;
    return 1.0f - std::exp(-kTwoPi * std::clamp(cutoff_hz, 20.0f, sample_rate_hz * 0.45f) / sample_rate_hz);
}
} // namespace

LipSyncAnalyzer::LipSyncAnalyzer(SoulMatrix& soul) noexcept : soul_(soul) {}

void LipSyncAnalyzer::set_morph_callback(on_avatar_morph_fn cb) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_morph_ = cb;
}

void LipSyncAnalyzer::set_thinking(bool thinking) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    thinking_ = thinking;
}

void LipSyncAnalyzer::clear_cues() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    cue_queue_.clear();
    cue_elapsed_sec_ = 0.0f;
}

void LipSyncAnalyzer::enqueue_viseme_cue(const VisemeCue& cue) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (cue_queue_.size() < 256) {
        cue_queue_.push_back(cue);
    }
}

void LipSyncAnalyzer::enqueue_phoneme_cue(const char* utf8_text, float total_duration_sec) noexcept {
    if (!utf8_text || utf8_text[0] == '\0' || total_duration_sec <= 0.0f) return;

    const size_t len = std::strlen(utf8_text);
    std::deque<VisemeCue> generated;
    for (size_t i = 0; i < len; ++i) {
        const unsigned char c = static_cast<unsigned char>(utf8_text[i]);
        const char ch = static_cast<char>(std::tolower(c));
        const char next = (i + 1 < len) ? static_cast<char>(std::tolower(static_cast<unsigned char>(utf8_text[i + 1]))) : '\0';

        VisemeCue v{};
        if (ch == 'a' || ch == 'h') {
            v.ah = (ch == 'a') ? 0.92f : 0.45f;
        } else if (ch == 'e' || ch == 'i' || ch == 'y') {
            v.ee = (ch == 'e' && next == 'e') ? 0.95f : 0.78f;
            if (ch == 'e' && next == 'e') ++i;
        } else if (ch == 'o' || ch == 'u' || ch == 'w') {
            v.oo = (ch == 'o' && next == 'o') ? 1.0f : 0.84f;
            if (ch == 'o' && next == 'o') ++i;
        } else if (ch == 'm' || ch == 'b' || ch == 'p') {
            v.mbp = 0.96f;
        } else if (ch == 'f' || ch == 'v') {
            v.fv = 0.92f;
        } else if (ch == ' ' || ch == ',' || ch == '.') {
            v.mbp = 0.18f;
        } else {
            // Consonants smoothly transition toward neutral open mouth
            v.ah = 0.24f;
            v.ee = 0.22f;
        }
        generated.push_back(v);
    }

    if (generated.empty()) return;
    const float per_cue = std::clamp(total_duration_sec / static_cast<float>(generated.size()), 0.03f, 0.22f);

    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& g : generated) {
        g.duration_sec = per_cue;
        if (cue_queue_.size() < 256) {
            cue_queue_.push_back(g);
        }
    }
}

float LipSyncAnalyzer::step_critically_damped(SpringState* state, float target, float omega, float dt) noexcept {
    if (!state || dt <= 0.0f) return target;
    const float clamped_dt = std::clamp(dt, 0.001f, 0.05f);
    const float x = state->value - target;
    const float exp_term = std::exp(-omega * clamped_dt);
    const float temp = (state->velocity + omega * x) * clamped_dt;
    state->velocity = (state->velocity - omega * temp) * exp_term;
    state->value = target + (x + temp) * exp_term;
    return state->value;
}

void LipSyncAnalyzer::compute_soul_acting(const soul_vector_pod_t& s,
                                          float speech_energy,
                                          float intrigue_boost,
                                          float phase_sec,
                                          float* out_brow,
                                          float* out_squint,
                                          float* out_tilt_deg) noexcept {
    // Fierce/furrowed when aggressive or heavily sarcastic; playfully raised when intrigued/joyful
    const float brow = (s.curiosity_intrigue + intrigue_boost * 0.4f) * 0.65f +
                       s.joy_playfulness * 0.30f -
                       std::max(0.0f, s.aggression_heat) * 0.72f -
                       s.sarcasm_sass * 0.24f;
    // Sultry/smirk/laugh squint when flirting, breathy, playful, or sarcastic; widen during intrigue
    const float squint = s.flirt_tease * 0.40f +
                         s.breathiness_intimacy * 0.28f +
                         s.banter_mischief * 0.22f +
                         std::max(0.0f, s.joy_playfulness) * 0.20f -
                         (s.curiosity_intrigue + intrigue_boost * 0.35f) * 0.45f;
    // Organic subtle head sway during speech (-6..+6 deg)
    const float sway_amp = (1.6f + s.flirt_tease * 1.9f + s.curiosity_intrigue * 1.5f +
                            std::abs(s.confidence_dominance) * 0.8f) *
                           (0.35f + 0.65f * speech_energy);
    const float bias_deg = s.sarcasm_sass * 1.8f + s.flirt_tease * 1.4f - s.confidence_dominance * 0.9f;
    const float tilt = bias_deg + std::sin(phase_sec * 1.85f) * sway_amp * 0.65f +
                       std::sin(phase_sec * 0.73f) * sway_amp * 0.35f;

    if (out_brow) *out_brow = std::clamp(brow, -1.0f, 1.0f);
    if (out_squint) *out_squint = std::clamp(squint, 0.0f, 1.0f);
    if (out_tilt_deg) *out_tilt_deg = std::clamp(tilt, -6.0f, 6.0f);
}

avatar_morph_pod_t LipSyncAnalyzer::analyze_chunk(const int16_t* pcm_samples,
                                                  size_t sample_count,
                                                  int32_t sample_rate_hz) noexcept {
    const float sr = sample_rate_hz > 0 ? static_cast<float>(sample_rate_hz) : 24000.0f;
    const float dt = sample_count > 0 ? static_cast<float>(sample_count) / sr : (1.0f / 60.0f);

    const float a120 = one_pole_coeff(120.0f, sr);
    const float a320 = one_pole_coeff(320.0f, sr);
    const float a750 = one_pole_coeff(750.0f, sr);
    const float a1350 = one_pole_coeff(1350.0f, sr);
    const float a2800 = one_pole_coeff(2800.0f, sr);
    const float a6500 = one_pole_coeff(6500.0f, sr);

    double sum_sq = 0.0;
    double e_mbp = 0.0;
    double e_oo = 0.0;
    double e_ah = 0.0;
    double e_ee = 0.0;
    double e_fv = 0.0;

    avatar_morph_pod_t morph{};
    on_avatar_morph_fn cb = nullptr;
    const auto s = soul_.get_current();

    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (pcm_samples && sample_count > 0) {
            for (size_t i = 0; i < sample_count; ++i) {
                const float x = static_cast<float>(pcm_samples[i]) / 32768.0f;
                sum_sq += static_cast<double>(x) * static_cast<double>(x);

                lp_120_ += a120 * (x - lp_120_);
                lp_320_ += a320 * (x - lp_320_);
                lp_750_ += a750 * (x - lp_750_);
                lp_1350_ += a1350 * (x - lp_1350_);
                lp_2800_ += a2800 * (x - lp_2800_);
                lp_6500_ += a6500 * (x - lp_6500_);

                const float b0 = lp_320_ - lp_120_;   // 120-320 Hz (m/b/p hum)
                const float b1 = lp_750_ - lp_320_;   // 320-750 Hz (oo/oh)
                const float b2 = lp_1350_ - lp_750_;  // 750-1350 Hz (ah/aa)
                const float b3 = lp_2800_ - lp_1350_; // 1350-2800 Hz (ee/ih)
                const float b4 = lp_6500_ - lp_2800_; // 2800-6500 Hz (f/v fricatives)

                e_mbp += static_cast<double>(b0 * b0);
                e_oo += static_cast<double>(b1 * b1);
                e_ah += static_cast<double>(b2 * b2);
                e_ee += static_cast<double>(b3 * b3);
                e_fv += static_cast<double>(b4 * b4);
            }
        }

        const float rms = sample_count > 0
            ? static_cast<float>(std::sqrt(sum_sq / static_cast<double>(sample_count)))
            : 0.0f;
        const float energy = std::clamp(rms * 5.2f, 0.0f, 1.0f);
        const double total_band = e_mbp + e_oo + e_ah + e_ee + e_fv + 1e-8;

        float spec_mbp = std::clamp(static_cast<float>(e_mbp / total_band) * 2.4f, 0.0f, 1.0f) * energy;
        float spec_oo = std::clamp(static_cast<float>(e_oo / total_band) * 2.6f, 0.0f, 1.0f) * energy;
        float spec_ah = std::clamp(static_cast<float>(e_ah / total_band) * 2.8f, 0.0f, 1.0f) * energy;
        float spec_ee = std::clamp(static_cast<float>(e_ee / total_band) * 3.0f, 0.0f, 1.0f) * energy;
        float spec_fv = std::clamp(static_cast<float>(e_fv / total_band) * 3.6f, 0.0f, 1.0f) * energy;

        // Pull upcoming coarticulated lookahead cue
        VisemeCue cue{};
        bool has_cue = false;
        if (!cue_queue_.empty()) {
            cue = cue_queue_.front();
            has_cue = true;
            cue_elapsed_sec_ += dt;
            if (cue_elapsed_sec_ >= cue.duration_sec) {
                cue_elapsed_sec_ -= cue.duration_sec;
                cue_queue_.pop_front();
            }
        }

        const float target_ah = has_cue ? (spec_ah * 0.55f + cue.ah * energy * 0.45f) : spec_ah;
        const float target_ee = has_cue ? (spec_ee * 0.55f + cue.ee * energy * 0.45f) : spec_ee;
        const float target_oo = has_cue ? (spec_oo * 0.55f + cue.oo * energy * 0.45f) : spec_oo;
        const float target_mbp = has_cue ? (spec_mbp * 0.50f + cue.mbp * (0.25f + 0.75f * energy) * 0.50f) : spec_mbp;
        const float target_fv = has_cue ? (spec_fv * 0.50f + cue.fv * energy * 0.50f) : spec_fv;

        // Critically damped spring interpolation (omega=28 rad/s -> crisp, zero robotic snap)
        const float omega = 28.0f;
        morph.viseme_ah = std::clamp(step_critically_damped(&ah_, target_ah, omega, dt), 0.0f, 1.0f);
        morph.viseme_ee = std::clamp(step_critically_damped(&ee_, target_ee, omega, dt), 0.0f, 1.0f);
        morph.viseme_oo = std::clamp(step_critically_damped(&oo_, target_oo, omega, dt), 0.0f, 1.0f);
        morph.viseme_mbp = std::clamp(step_critically_damped(&mbp_, target_mbp, 34.0f, dt), 0.0f, 1.0f);
        morph.viseme_fv = std::clamp(step_critically_damped(&fv_, target_fv, 32.0f, dt), 0.0f, 1.0f);

        phase_sec_ += dt;
        float t_brow = 0.0f;
        float t_squint = 0.0f;
        float t_tilt = 0.0f;
        compute_soul_acting(s, energy, target_oo * 0.7f, phase_sec_, &t_brow, &t_squint, &t_tilt);

        morph.brow_tilt = std::clamp(step_critically_damped(&brow_, t_brow, 10.0f, dt), -1.0f, 1.0f);
        morph.eye_squint = std::clamp(step_critically_damped(&squint_, t_squint, 10.0f, dt), 0.0f, 1.0f);
        morph.head_tilt_deg = std::clamp(step_critically_damped(&head_tilt_, t_tilt, 7.5f, dt), -6.0f, 6.0f);
        morph.eye_glow = std::clamp(0.45f + energy * 0.50f + (thinking_ ? 0.16f : 0.0f), 0.30f, 1.0f);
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
        const float dt = 0.016f;
        phase_sec_ += dt;
        morph.viseme_ah = std::clamp(step_critically_damped(&ah_, 0.0f, 22.0f, dt), 0.0f, 1.0f);
        morph.viseme_ee = std::clamp(step_critically_damped(&ee_, 0.0f, 22.0f, dt), 0.0f, 1.0f);
        morph.viseme_oo = std::clamp(step_critically_damped(&oo_, 0.0f, 22.0f, dt), 0.0f, 1.0f);
        morph.viseme_mbp = std::clamp(step_critically_damped(&mbp_, 0.0f, 22.0f, dt), 0.0f, 1.0f);
        morph.viseme_fv = std::clamp(step_critically_damped(&fv_, 0.0f, 22.0f, dt), 0.0f, 1.0f);

        float glow = thinking_ ? 0.88f : (0.42f + 0.14f * std::sin(static_cast<float>(now_ms) * 0.004f));
        float blink_squint = 0.0f;
        if (now_ms >= next_blink_ms_) {
            if (now_ms < next_blink_ms_ + 135) {
                glow = 0.30f;
                blink_squint = 1.0f; // Natural organic blink closure
            } else {
                next_blink_ms_ = now_ms + 3000 + (now_ms % 1800);
            }
        }

        float t_brow = 0.0f;
        float t_squint = 0.0f;
        float t_tilt = 0.0f;
        compute_soul_acting(s, 0.0f, 0.0f, phase_sec_, &t_brow, &t_squint, &t_tilt);
        t_squint = std::max(t_squint, blink_squint);

        morph.brow_tilt = std::clamp(step_critically_damped(&brow_, t_brow, 8.0f, dt), -1.0f, 1.0f);
        morph.eye_squint = std::clamp(step_critically_damped(&squint_, t_squint, 20.0f, dt), 0.0f, 1.0f);
        morph.head_tilt_deg = std::clamp(step_critically_damped(&head_tilt_, t_tilt, 5.5f, dt), -6.0f, 6.0f);
        morph.eye_glow = std::clamp(glow, 0.30f, 1.0f);
        cb = on_morph_;
    }
    if (cb) cb(&morph);
}

} // namespace izanami
