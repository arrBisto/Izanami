#pragma once
#include "izanami_c_abi.h"
#include "soul_matrix.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>

namespace izanami {

class LipSyncAnalyzer {
public:
    explicit LipSyncAnalyzer(SoulMatrix& soul) noexcept;

    void set_morph_callback(on_avatar_morph_fn cb) noexcept;
    void set_thinking(bool thinking) noexcept;

    // Inline 60 FPS RMS + 3-band formant analyzer (16 ms chunks @ 24 kHz = 384 samples)
    avatar_morph_pod_t analyze_chunk(const int16_t* pcm_samples,
                                     size_t sample_count,
                                     int32_t sample_rate_hz) noexcept;

    void tick_idle(uint64_t now_ms) noexcept;

private:
    SoulMatrix& soul_;
    on_avatar_morph_fn on_morph_ = nullptr;
    mutable std::mutex mutex_;
    float jaw_env_ = 0.0f;
    float wide_env_ = 0.0f;
    float round_env_ = 0.0f;
    bool thinking_ = false;
    uint64_t next_blink_ms_ = 3600;
};

} // namespace izanami
