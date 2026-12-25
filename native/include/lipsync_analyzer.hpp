#pragma once
#include "izanami_c_abi.h"
#include "soul_matrix.hpp"
#include <cstddef>
#include <cstdint>
#include <deque>
#include <mutex>

namespace izanami {

struct VisemeCue {
    float ah = 0.0f;
    float ee = 0.0f;
    float oo = 0.0f;
    float mbp = 0.0f;
    float fv = 0.0f;
    float duration_sec = 0.08f;
};

struct SpringState {
    float value = 0.0f;
    float velocity = 0.0f;
};

class LipSyncAnalyzer {
public:
    explicit LipSyncAnalyzer(SoulMatrix& soul) noexcept;

    void set_morph_callback(on_avatar_morph_fn cb) noexcept;
    void set_thinking(bool thinking) noexcept;

    // Queues phoneme/text coarticulation lookahead cues before/during TTS synthesis.
    void enqueue_phoneme_cue(const char* utf8_text, float total_duration_sec) noexcept;
    void enqueue_viseme_cue(const VisemeCue& cue) noexcept;
    void clear_cues() noexcept;

    // Inline 60 FPS 5-band spectral formant + coarticulated lookahead analyzer (384 samples @ 24 kHz).
    avatar_morph_pod_t analyze_chunk(const int16_t* pcm_samples,
                                     size_t sample_count,
                                     int32_t sample_rate_hz) noexcept;

    void tick_idle(uint64_t now_ms) noexcept;

private:
    static float step_critically_damped(SpringState* state, float target, float omega, float dt) noexcept;
    static void compute_soul_acting(const soul_vector_pod_t& s,
                                    float speech_energy,
                                    float intrigue_boost,
                                    float phase_sec,
                                    float* out_brow,
                                    float* out_squint,
                                    float* out_tilt_deg) noexcept;

    SoulMatrix& soul_;
    on_avatar_morph_fn on_morph_ = nullptr;
    mutable std::mutex mutex_;

    SpringState ah_{};
    SpringState ee_{};
    SpringState oo_{};
    SpringState mbp_{};
    SpringState fv_{};
    SpringState brow_{};
    SpringState squint_{};
    SpringState head_tilt_{};

    std::deque<VisemeCue> cue_queue_;
    float cue_elapsed_sec_ = 0.0f;

    // Lightweight 1-pole cascade states for 5 formant energy bands
    float lp_120_ = 0.0f;
    float lp_320_ = 0.0f;
    float lp_750_ = 0.0f;
    float lp_1350_ = 0.0f;
    float lp_2800_ = 0.0f;
    float lp_6500_ = 0.0f;

    float phase_sec_ = 0.0f;
    bool thinking_ = false;
    uint64_t next_blink_ms_ = 3600;
};

} // namespace izanami
