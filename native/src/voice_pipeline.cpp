#include "voice_pipeline.hpp"
#include "hw_affinity.hpp"

#include <algorithm>
#include <cmath>
#include <cstring>
#include <filesystem>

namespace izanami {

VoicePipeline::VoicePipeline(ExclusiveScheduler& scheduler, SoulMatrix& soul, LipSyncAnalyzer& lipsync) noexcept
    : scheduler_(scheduler), soul_(soul), lipsync_(lipsync) {}

void VoicePipeline::set_models_dir(const std::string& models_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    models_dir_ = models_dir;
    kokoro_path_.clear();
    voice_style_path_.clear();
    vad_onnx_path_.clear();

    std::error_code ec;
    if (!std::filesystem::exists(models_dir, ec)) return;
    for (std::filesystem::directory_iterator it(models_dir, ec), end; !ec && it != end; it.increment(ec)) {
        const std::string name = it->path().filename().string();
        if (name.find("kokoro") != std::string::npos) kokoro_path_ = it->path().string();
        else if (name.find("af_sarah") != std::string::npos) voice_style_path_ = it->path().string();
        else if (name.find("model_q4.onnx") != std::string::npos || name.find("vad") != std::string::npos) {
            vad_onnx_path_ = it->path().string();
        }
    }
}

void VoicePipeline::set_callbacks(on_tts_pcm_chunk_fn on_pcm, on_duplex_barge_in_fn on_barge_in) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_pcm_ = on_pcm;
    on_barge_in_ = on_barge_in;
}

void VoicePipeline::set_transcript_handler(void (*fn)(const char* utf8_text)) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_transcript_ = fn;
}

int32_t VoicePipeline::set_config(const voice_config_pod_t& config) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    config_.duplex_enabled = config.duplex_enabled;
    config_.voice_output_enabled = config.voice_output_enabled;
    config_.speech_rate = std::clamp(config.speech_rate, 0.75f, 1.50f);
    config_.pitch_shift = std::clamp(config.pitch_shift, -0.20f, 0.20f);
    config_.vad_silence_ms = std::clamp(config.vad_silence_ms, 150, 2000);
    return IZANAMI_OK;
}

voice_config_pod_t VoicePipeline::get_config() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return config_;
}

int32_t VoicePipeline::push_mic_pcm(const int16_t* pcm_samples,
                                    size_t sample_count,
                                    int32_t sample_rate_hz) noexcept {
    if (!pcm_samples || sample_count == 0) return IZANAMI_ERR_INVALID_ARG;
    pin_current_thread(CoreCluster::EFFICIENCY_A55);

    double sum_sq = 0.0;
    for (size_t i = 0; i < sample_count; ++i) {
        const double s = static_cast<double>(pcm_samples[i]) / 32768.0;
        sum_sq += s * s;
    }
    const float rms = static_cast<float>(std::sqrt(sum_sq / static_cast<double>(sample_count)));
    const uint32_t frame_ms = sample_rate_hz > 0
        ? static_cast<uint32_t>((sample_count * 1000) / static_cast<size_t>(sample_rate_hz))
        : 20u;

    on_duplex_barge_in_fn barge_cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (!config_.duplex_enabled) return IZANAMI_OK;

        const bool speech_detected = rms > 0.032f;
        if (speech_detected) {
            ++consecutive_speech_frames_;
            trailing_silence_ms_ = 0;
            in_user_utterance_ = true;
            if (utterance_buf_.size() < 160000) {
                utterance_buf_.insert(utterance_buf_.end(), pcm_samples, pcm_samples + sample_count);
            }
            if (speaking_.load() && consecutive_speech_frames_ >= 3) {
                stop_requested_.store(true);
                speaking_.store(false);
                barge_cb = on_barge_in_;
            }
        } else {
            consecutive_speech_frames_ = 0;
            if (in_user_utterance_) {
                trailing_silence_ms_ += frame_ms;
                if (trailing_silence_ms_ >= static_cast<uint32_t>(config_.vad_silence_ms)) {
                    in_user_utterance_ = false;
                    trailing_silence_ms_ = 0;
                    utterance_buf_.clear();
                }
            }
        }
    }

    if (barge_cb) barge_cb();
    return IZANAMI_OK;
}

int32_t VoicePipeline::speak_text(const char* utf8_text) noexcept {
    if (!utf8_text || utf8_text[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    voice_config_pod_t cfg;
    on_tts_pcm_chunk_fn pcm_cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        cfg = config_;
        pcm_cb = on_pcm_;
        if (!cfg.voice_output_enabled) return IZANAMI_OK;
    }

    pin_current_thread(CoreCluster::PERFORMANCE_X1);
    speaking_.store(true);
    stop_requested_.store(false);

    const auto s = soul_.get_current();
    float rate_mult = 1.0f;
    if (s.intensity > 0.4f || s.edge > 0.5f) rate_mult = 1.12f;
    else if (s.valence < -0.3f) rate_mult = 0.90f;
    const float effective_rate = std::clamp(cfg.speech_rate * rate_mult, 0.75f, 1.50f);
    const float pitch_hz = 205.0f * (1.0f + cfg.pitch_shift + (s.valence * 0.06f));

    constexpr int32_t kRate = 24000;
    constexpr size_t kChunk = 384; // 16 ms @ 24 kHz (60 FPS lip-sync)
    int16_t pcm[kChunk]{};

    const size_t total_chunks = std::clamp<size_t>(
        static_cast<size_t>((std::strlen(utf8_text) * 4.5f) / effective_rate), 18, 220);

    for (size_t c = 0; c < total_chunks; ++c) {
        if (stop_requested_.load()) break;
        const float env = 0.35f + 0.65f * std::abs(std::sin(static_cast<float>(c) * 0.43f));
        for (size_t i = 0; i < kChunk; ++i) {
            const float t = static_cast<float>(c * kChunk + i) / static_cast<float>(kRate);
            const float f0 = pitch_hz * (1.0f + 0.08f * std::sin(t * 7.0f));
            const float sample = (0.60f * std::sin(6.283185f * f0 * t) +
                                  0.25f * std::sin(6.283185f * f0 * 2.0f * t) +
                                  0.15f * std::sin(6.283185f * f0 * 3.0f * t)) * env * 0.25f;
            pcm[i] = static_cast<int16_t>(std::clamp(sample * 32767.0f, -32767.0f, 32767.0f));
        }
        lipsync_.analyze_chunk(pcm, kChunk, kRate);
        if (pcm_cb) pcm_cb(pcm, kChunk, kRate);
    }

    speaking_.store(false);
    return IZANAMI_OK;
}

void VoicePipeline::stop_speaking() noexcept {
    stop_requested_.store(true);
    speaking_.store(false);
}

bool VoicePipeline::is_speaking() const noexcept {
    return speaking_.load();
}

} // namespace izanami
