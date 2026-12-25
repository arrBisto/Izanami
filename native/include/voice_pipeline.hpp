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
    enum class VocalTagType {
        SPEECH,
        INHALE,
        SIGH,
        CHUCKLE,
        GASP,
        INTRIGUE_OOO,
        HMM,
        UGH,
        PAUSE_SHORT,
        PAUSE_DRAMATIC
    };

    struct VocalSegment {
        VocalTagType type = VocalTagType::SPEECH;
        std::string text;
    };

    struct BiquadState {
        float b0 = 1.0f, b1 = 0.0f, b2 = 0.0f, a1 = 0.0f, a2 = 0.0f;
        float x1 = 0.0f, x2 = 0.0f, y1 = 0.0f, y2 = 0.0f;
        float process(float x) noexcept;
        void reset() noexcept;
    };

    void load_style_embedding_locked() noexcept;
    std::vector<float> modulate_style_vector(const soul_vector_pod_t& soul) const noexcept;
    static std::vector<VocalSegment> parse_vocal_segments(const char* utf8_text,
                                                          const soul_vector_pod_t& soul) noexcept;

    void emit_float_buffer(std::vector<float>& buf,
                           int32_t sample_rate,
                           const soul_vector_pod_t& soul,
                           on_tts_pcm_chunk_fn pcm_cb) noexcept;

    void apply_studio_mastering(std::vector<float>& samples,
                                int32_t sample_rate,
                                const soul_vector_pod_t& soul) noexcept;

    void synth_inhale(std::vector<float>* out, int32_t sr, float duration_ms, float breathiness) noexcept;
    void synth_sigh(std::vector<float>* out, int32_t sr, float breathiness) noexcept;
    void synth_chuckle(std::vector<float>* out, int32_t sr, float base_pitch_hz) noexcept;
    void synth_gasp(std::vector<float>* out, int32_t sr, float breathiness) noexcept;
    void synth_intrigue_ooo(std::vector<float>* out, int32_t sr, float base_pitch_hz, float breathiness) noexcept;
    void synth_hmm_or_ugh(std::vector<float>* out, int32_t sr, float base_pitch_hz, bool is_ugh) noexcept;
    void synth_speech_phrase(std::vector<float>* out,
                             int32_t sr,
                             const std::string& text,
                             const soul_vector_pod_t& soul,
                             const std::vector<float>& style_vec,
                             float base_pitch_hz,
                             float effective_rate,
                             bool question_rise) noexcept;
    void synth_pause(std::vector<float>* out, int32_t sr, float duration_ms) noexcept;

    static float next_pink_noise(uint32_t* rng_state, float b_states[3]) noexcept;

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
    std::vector<float> base_style_vec_;

    // Mastering filter states
    BiquadState presence_shelf_{};
    BiquadState de_esser_band_{};
    float comp_env_ = 0.0f;
    std::vector<float> room_delay_;
    size_t room_cursor_ = 0;

    uint32_t noise_rng_ = 0x5A17C93DU;
    float pink_b_[3]{};

    std::atomic<bool> speaking_{false};
    std::atomic<bool> stop_requested_{false};
    uint32_t consecutive_speech_frames_ = 0;
    uint32_t trailing_silence_ms_ = 0;
    bool in_user_utterance_ = false;
    std::vector<int16_t> utterance_buf_;
};

} // namespace izanami
