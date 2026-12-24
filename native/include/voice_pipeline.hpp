#pragma once
#include "exclusive_scheduler.hpp"
#include "izanami_c_abi.h"
#include "lipsync_analyzer.hpp"
#include "soul_matrix.hpp"
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

class VoicePipeline {
public:
    VoicePipeline(ExclusiveScheduler& scheduler, SoulMatrix& soul, LipSyncAnalyzer& lipsync) noexcept;

    void set_models_dir(const std::string& models_dir) noexcept;
    void set_callbacks(on_tts_pcm_chunk_fn on_pcm, on_duplex_barge_in_fn on_barge_in) noexcept;
    void set_transcript_handler(void (*fn)(const char* utf8_text)) noexcept;

    int32_t set_config(const voice_config_pod_t& config) noexcept;
    voice_config_pod_t get_config() const noexcept;

    int32_t push_mic_pcm(const int16_t* pcm_samples, size_t sample_count, int32_t sample_rate_hz) noexcept;
    int32_t speak_text(const char* utf8_text) noexcept;
    void stop_speaking() noexcept;
    bool is_speaking() const noexcept;

private:
    ExclusiveScheduler& scheduler_;
    SoulMatrix& soul_;
    LipSyncAnalyzer& lipsync_;
    on_tts_pcm_chunk_fn on_pcm_ = nullptr;
    on_duplex_barge_in_fn on_barge_in_ = nullptr;
    void (*on_transcript_)(const char*) = nullptr;

    mutable std::mutex mutex_;
    voice_config_pod_t config_{false, true, 1.0f, 0.0f, 450};
    std::string models_dir_;
    std::string kokoro_path_;
    std::string voice_style_path_;
    std::string vad_onnx_path_;

    std::atomic<bool> speaking_{false};
    std::atomic<bool> stop_requested_{false};
    uint32_t consecutive_speech_frames_ = 0;
    uint32_t trailing_silence_ms_ = 0;
    bool in_user_utterance_ = false;
    std::vector<int16_t> utterance_buf_;
};

} // namespace izanami
