#include "voice_pipeline.hpp"
#include "hw_affinity.hpp"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <utility>

namespace izanami {

namespace {
constexpr float kTwoPi = 6.283185307f;
constexpr int32_t kSampleRate = 24000;
constexpr size_t kLipSyncChunk = 384; // 16 ms @ 24 kHz (60 FPS lip-sync)

std::string to_lower_copy(const std::string& s) noexcept {
    std::string out;
    out.reserve(s.size());
    for (char c : s) out.push_back(static_cast<char>(std::tolower(static_cast<unsigned char>(c))));
    return out;
}

float biquad_low_shelf_coeff(float gain_db, float freq_hz, float sr,
                             float* b0, float* b1, float* b2, float* a1, float* a2) noexcept {
    const float A = std::pow(10.0f, gain_db / 40.0f);
    const float w0 = kTwoPi * freq_hz / sr;
    const float cw = std::cos(w0);
    const float sw = std::sin(w0);
    const float alpha = sw * 0.70710678f;
    const float two_sqrt_a_alpha = 2.0f * std::sqrt(A) * alpha;
    const float a0 = (A + 1.0f) + (A - 1.0f) * cw + two_sqrt_a_alpha;
    *b0 = (A * ((A + 1.0f) - (A - 1.0f) * cw + two_sqrt_a_alpha)) / a0;
    *b1 = (2.0f * A * ((A - 1.0f) - (A + 1.0f) * cw)) / a0;
    *b2 = (A * ((A + 1.0f) - (A - 1.0f) * cw - two_sqrt_a_alpha)) / a0;
    *a1 = (-2.0f * ((A - 1.0f) + (A + 1.0f) * cw)) / a0;
    *a2 = ((A + 1.0f) + (A - 1.0f) * cw - two_sqrt_a_alpha) / a0;
    return a0;
}

void biquad_bandpass_coeff(float freq_hz, float q, float sr,
                           float* b0, float* b1, float* b2, float* a1, float* a2) noexcept {
    const float w0 = kTwoPi * freq_hz / sr;
    const float cw = std::cos(w0);
    const float alpha = std::sin(w0) / (2.0f * q);
    const float a0 = 1.0f + alpha;
    *b0 = alpha / a0;
    *b1 = 0.0f;
    *b2 = -alpha / a0;
    *a1 = (-2.0f * cw) / a0;
    *a2 = (1.0f - alpha) / a0;
}
} // namespace

float VoicePipeline::BiquadState::process(float x) noexcept {
    const float y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
    x2 = x1;
    x1 = x;
    y2 = y1;
    y1 = y;
    return y;
}

void VoicePipeline::BiquadState::reset() noexcept {
    x1 = x2 = y1 = y2 = 0.0f;
}

VoicePipeline::VoicePipeline(ExclusiveScheduler& scheduler, SoulMatrix& soul, LipSyncAnalyzer& lipsync) noexcept
    : scheduler_(scheduler), soul_(soul), lipsync_(lipsync) {
    // Configure warm close-mic mastering filters (+2.5 dB @ 220 Hz shelf & 6.5 kHz de-esser detector)
    biquad_low_shelf_coeff(2.5f, 220.0f, static_cast<float>(kSampleRate),
                           &presence_shelf_.b0, &presence_shelf_.b1, &presence_shelf_.b2,
                           &presence_shelf_.a1, &presence_shelf_.a2);
    biquad_bandpass_coeff(6500.0f, 2.2f, static_cast<float>(kSampleRate),
                          &de_esser_band_.b0, &de_esser_band_.b1, &de_esser_band_.b2,
                          &de_esser_band_.a1, &de_esser_band_.a2);
    room_delay_.assign(static_cast<size_t>(kSampleRate * 0.022f), 0.0f);
}

void VoicePipeline::set_models_dir(const std::string& models_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    models_dir_ = models_dir;
    kokoro_path_.clear();
    voice_style_path_.clear();
    vad_onnx_path_.clear();
    base_style_vec_.clear();

    std::error_code ec;
    if (!std::filesystem::exists(models_dir, ec)) return;
    for (std::filesystem::directory_iterator it(models_dir, ec), end; !ec && it != end; it.increment(ec)) {
        const std::string name = to_lower_copy(it->path().filename().string());
        if (name.find("kokoro") != std::string::npos) kokoro_path_ = it->path().string();
        else if (name.find("af_sarah") != std::string::npos) voice_style_path_ = it->path().string();
        else if (name.find("model_q4.onnx") != std::string::npos || name.find("vad") != std::string::npos) {
            vad_onnx_path_ = it->path().string();
        }
    }
    load_style_embedding_locked();
}

void VoicePipeline::load_style_embedding_locked() noexcept {
    base_style_vec_.assign(256, 0.0f);
    if (voice_style_path_.empty()) return;
    FILE* fp = std::fopen(voice_style_path_.c_str(), "rb");
    if (!fp) return;
    const size_t read_floats = std::fread(base_style_vec_.data(), sizeof(float), 256, fp);
    std::fclose(fp);
    if (read_floats == 0) {
        base_style_vec_.assign(256, 0.0f);
    }
}

std::vector<float> VoicePipeline::modulate_style_vector(const soul_vector_pod_t& soul) const noexcept {
    std::vector<float> blended;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        blended = base_style_vec_.empty() ? std::vector<float>(256, 0.0f) : base_style_vec_;
    }
    // Modulate af_sarah.bin style dimensions smoothly across the 12-axis emotional vector
    const float axes[10] = {
        soul.joy_playfulness,
        soul.warmth_affection,
        soul.flirt_tease,
        soul.sarcasm_sass,
        soul.banter_mischief,
        soul.dark_dirty_humor,
        soul.aggression_heat,
        soul.curiosity_intrigue,
        soul.confidence_dominance,
        soul.breathiness_intimacy
    };
    for (size_t i = 0; i < blended.size(); ++i) {
        const float mod = axes[i % 10] * 0.14f;
        blended[i] = std::clamp(blended[i] * (1.0f + mod) + mod * 0.05f, -4.0f, 4.0f);
    }
    return blended;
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

float VoicePipeline::next_pink_noise(uint32_t* rng_state, float b_states[3]) noexcept {
    uint32_t x = *rng_state;
    x ^= x << 13;
    x ^= x >> 17;
    x ^= x << 5;
    *rng_state = x;
    const float white = (static_cast<float>(x & 0xFFFFU) / 32768.0f) - 1.0f;
    // Fast Paul Kellet 3-pole pink noise approximation
    b_states[0] = 0.99765f * b_states[0] + white * 0.0990460f;
    b_states[1] = 0.96300f * b_states[1] + white * 0.2965164f;
    b_states[2] = 0.57000f * b_states[2] + white * 1.0526913f;
    return (b_states[0] + b_states[1] + b_states[2] + white * 0.1848f) * 0.18f;
}

std::vector<VoicePipeline::VocalSegment> VoicePipeline::parse_vocal_segments(
    const char* utf8_text,
    const soul_vector_pod_t& soul) noexcept {
    std::vector<VocalSegment> segs;
    if (!utf8_text || utf8_text[0] == '\0') return segs;

    const std::string src(utf8_text);
    const size_t n = src.size();
    const bool emotional_breath = (n > 44) || (soul.breathiness_intimacy > 0.35f) ||
                                  (soul.flirt_tease > 0.45f) || (soul.aggression_heat > 0.45f);
    if (emotional_breath && src.find("*inhale*") == std::string::npos) {
        segs.push_back(VocalSegment{VocalTagType::INHALE, ""});
    }

    size_t i = 0;
    std::string cur;
    auto flush_speech = [&segs, &cur]() noexcept {
        if (!cur.empty()) {
            const std::string low = to_lower_copy(cur);
            if (low.find("oooo") != std::string::npos || low.find("ooh") != std::string::npos) {
                const size_t p = low.find("oo");
                if (p > 0) segs.push_back(VocalSegment{VocalTagType::SPEECH, cur.substr(0, p)});
                segs.push_back(VocalSegment{VocalTagType::INTRIGUE_OOO, "oooo"});
                size_t end_o = p;
                while (end_o < cur.size() && (low[end_o] == 'o' || low[end_o] == 'h' || low[end_o] == '.')) ++end_o;
                if (end_o < cur.size()) segs.push_back(VocalSegment{VocalTagType::SPEECH, cur.substr(end_o)});
            } else {
                segs.push_back(VocalSegment{VocalTagType::SPEECH, cur});
            }
            cur.clear();
        }
    };

    while (i < n) {
        if (src[i] == '*') {
            const size_t close = src.find('*', i + 1);
            if (close != std::string::npos && close - i <= 20) {
                const std::string tag = to_lower_copy(src.substr(i + 1, close - i - 1));
                if (tag == "sigh" || tag == "sighs") {
                    flush_speech();
                    segs.push_back(VocalSegment{VocalTagType::SIGH, ""});
                    i = close + 1;
                    continue;
                } else if (tag == "inhale" || tag == "breath" || tag == "breathes") {
                    flush_speech();
                    segs.push_back(VocalSegment{VocalTagType::INHALE, ""});
                    i = close + 1;
                    continue;
                } else if (tag == "chuckle" || tag == "chuckles" || tag == "laugh" || tag == "giggle") {
                    flush_speech();
                    segs.push_back(VocalSegment{VocalTagType::CHUCKLE, ""});
                    i = close + 1;
                    continue;
                } else if (tag == "gasp" || tag == "gasps") {
                    flush_speech();
                    segs.push_back(VocalSegment{VocalTagType::GASP, ""});
                    i = close + 1;
                    continue;
                }
            }
        }
        if (src[i] == '.' && i + 2 < n && src[i + 1] == '.' && src[i + 2] == '.') {
            flush_speech();
            segs.push_back(VocalSegment{VocalTagType::PAUSE_DRAMATIC, ""});
            i += 3;
            continue;
        }
        if (src[i] == ',' || src[i] == ';' || src[i] == ':') {
            cur.push_back(src[i]);
            flush_speech();
            segs.push_back(VocalSegment{
                (soul.sarcasm_sass > 0.55f || soul.flirt_tease > 0.55f)
                    ? VocalTagType::PAUSE_DRAMATIC
                    : VocalTagType::PAUSE_SHORT,
                ""
            });
            ++i;
            continue;
        }
        cur.push_back(src[i]);
        ++i;
    }
    flush_speech();

    // Detect standalone "hmm" / "ugh"
    std::vector<VocalSegment> refined;
    refined.reserve(segs.size());
    for (auto& seg : segs) {
        if (seg.type == VocalTagType::SPEECH) {
            const std::string low = to_lower_copy(seg.text);
            if (low.find("hmm") != std::string::npos && seg.text.size() <= 10) {
                refined.push_back(VocalSegment{VocalTagType::HMM, ""});
                continue;
            }
            if (low.find("ugh") != std::string::npos && seg.text.size() <= 10) {
                refined.push_back(VocalSegment{VocalTagType::UGH, ""});
                continue;
            }
        }
        refined.push_back(std::move(seg));
    }
    return refined;
}

void VoicePipeline::synth_inhale(std::vector<float>* out, int32_t sr, float duration_ms, float breathiness) noexcept {
    const size_t count = static_cast<size_t>(sr * (duration_ms / 1000.0f));
    float lp = 0.0f;
    float hp_prev = 0.0f;
    const float gain = 0.14f + breathiness * 0.18f;
    lipsync_.enqueue_viseme_cue(VisemeCue{0.32f, 0.18f, 0.22f, 0.0f, 0.0f, duration_ms / 1000.0f});
    for (size_t i = 0; i < count; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(std::max<size_t>(1, count));
        const float env = std::sin(u * 3.14159265f) * (0.45f + 0.55f * u);
        const float n = next_pink_noise(&noise_rng_, pink_b_);
        lp += 0.22f * (n - lp);
        const float bp = lp - hp_prev;
        hp_prev = lp * 0.72f;
        const float tract = std::sin(kTwoPi * (680.0f + 220.0f * u) * static_cast<float>(i) / static_cast<float>(sr)) * 0.03f;
        out->push_back((bp * 1.4f + tract) * env * gain);
    }
}

void VoicePipeline::synth_sigh(std::vector<float>* out, int32_t sr, float breathiness) noexcept {
    constexpr float kDurationSec = 0.380f;
    const size_t count = static_cast<size_t>(sr * kDurationSec);
    float phase = 0.0f;
    float lp = 0.0f;
    lipsync_.enqueue_viseme_cue(VisemeCue{0.58f, 0.10f, 0.35f, 0.0f, 0.0f, kDurationSec});
    for (size_t i = 0; i < count; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(std::max<size_t>(1, count));
        const float env = std::sin(std::pow(u, 0.65f) * 3.14159265f);
        const float f0 = 240.0f - (240.0f - 145.0f) * u;
        phase += kTwoPi * f0 / static_cast<float>(sr);
        const float voiced = (std::sin(phase) * 0.52f + std::sin(phase * 2.0f) * 0.16f) * (1.0f - u * 0.45f);
        const float n = next_pink_noise(&noise_rng_, pink_b_);
        lp += 0.18f * (n - lp);
        const float air = lp * (0.85f + breathiness * 0.85f);
        out->push_back((voiced * 0.24f + air * 0.34f) * env);
    }
}

void VoicePipeline::synth_chuckle(std::vector<float>* out, int32_t sr, float base_pitch_hz) noexcept {
    // 3 rapid 55 ms rhythmic voiced/aspirated bursts with natural pitch decay
    const size_t burst_len = static_cast<size_t>(sr * 0.055f);
    const size_t gap_len = static_cast<size_t>(sr * 0.042f);
    for (int b = 0; b < 3; ++b) {
        const float f_start = base_pitch_hz * (1.28f - static_cast<float>(b) * 0.11f);
        float phase = 0.0f;
        lipsync_.enqueue_viseme_cue(VisemeCue{0.62f, 0.68f, 0.0f, 0.0f, 0.0f, 0.055f});
        for (size_t i = 0; i < burst_len; ++i) {
            const float u = static_cast<float>(i) / static_cast<float>(burst_len);
            const float env = std::sin(u * 3.14159265f);
            phase += kTwoPi * (f_start * (1.0f - 0.18f * u)) / static_cast<float>(sr);
            const float voiced = std::sin(phase) * 0.55f + std::sin(phase * 2.0f) * 0.22f;
            const float asp = next_pink_noise(&noise_rng_, pink_b_) * 0.42f;
            out->push_back((voiced * 0.24f + asp * 0.20f) * env);
        }
        lipsync_.enqueue_viseme_cue(VisemeCue{0.18f, 0.40f, 0.0f, 0.25f, 0.0f, 0.042f});
        out->insert(out->end(), gap_len, 0.0f);
    }
}

void VoicePipeline::synth_gasp(std::vector<float>* out, int32_t sr, float breathiness) noexcept {
    const size_t count = static_cast<size_t>(sr * 0.165f);
    float hp_prev = 0.0f;
    lipsync_.enqueue_viseme_cue(VisemeCue{0.85f, 0.10f, 0.30f, 0.0f, 0.0f, 0.165f});
    for (size_t i = 0; i < count; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(count);
        const float env = std::pow(std::sin(u * 3.14159265f), 0.7f);
        const float n = next_pink_noise(&noise_rng_, pink_b_);
        const float hp = n - hp_prev;
        hp_prev = n * 0.80f;
        out->push_back(hp * env * (0.30f + breathiness * 0.22f));
    }
}

void VoicePipeline::synth_intrigue_ooo(std::vector<float>* out, int32_t sr, float base_pitch_hz, float breathiness) noexcept {
    // Rising-then-curling "Ooo" vowel formant contour (F1=320 Hz, F2=850 Hz) + 5.5 Hz ±12 cents vibrato
    constexpr float kDurationSec = 0.340f;
    const size_t count = static_cast<size_t>(sr * kDurationSec);
    float phase_f0 = 0.0f;
    float phase_f1 = 0.0f;
    float phase_f2 = 0.0f;
    lipsync_.enqueue_viseme_cue(VisemeCue{0.10f, 0.05f, 1.0f, 0.0f, 0.0f, kDurationSec});
    for (size_t i = 0; i < count; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(count);
        const float t = static_cast<float>(i) / static_cast<float>(sr);
        const float env = std::sin(std::pow(u, 0.6f) * 3.14159265f);
        const float curl = 1.0f + 0.26f * std::sin(u * 3.14159265f * 0.85f) - 0.08f * u * u;
        const float vibrato = std::pow(2.0f, (12.0f / 1200.0f) * std::sin(kTwoPi * 5.5f * t));
        const float f0 = base_pitch_hz * curl * vibrato;
        phase_f0 += kTwoPi * f0 / static_cast<float>(sr);
        phase_f1 += kTwoPi * 320.0f / static_cast<float>(sr);
        phase_f2 += kTwoPi * 850.0f / static_cast<float>(sr);
        const float tone = std::sin(phase_f0) * 0.45f + std::sin(phase_f1) * 0.38f + std::sin(phase_f2) * 0.17f;
        const float breath = next_pink_noise(&noise_rng_, pink_b_) * (0.06f + breathiness * 0.14f);
        out->push_back((tone * 0.30f + breath) * env);
    }
}

void VoicePipeline::synth_hmm_or_ugh(std::vector<float>* out, int32_t sr, float base_pitch_hz, bool is_ugh) noexcept {
    constexpr float kDurationSec = 0.240f;
    const size_t count = static_cast<size_t>(sr * kDurationSec);
    float phase = 0.0f;
    if (is_ugh) {
        lipsync_.enqueue_viseme_cue(VisemeCue{0.68f, 0.12f, 0.22f, 0.0f, 0.0f, kDurationSec});
    } else {
        lipsync_.enqueue_viseme_cue(VisemeCue{0.05f, 0.05f, 0.05f, 0.95f, 0.0f, kDurationSec});
    }
    for (size_t i = 0; i < count; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(count);
        const float env = std::sin(u * 3.14159265f);
        const float contour = is_ugh ? (0.94f - 0.22f * u) : (0.92f + 0.20f * u);
        phase += kTwoPi * (base_pitch_hz * contour) / static_cast<float>(sr);
        const float tone = std::sin(phase) * (is_ugh ? 0.55f : 0.72f) + std::sin(phase * 2.0f) * 0.20f;
        const float grit = is_ugh ? (next_pink_noise(&noise_rng_, pink_b_) * 0.22f) : 0.0f;
        out->push_back((tone * 0.24f + grit) * env);
    }
}

void VoicePipeline::synth_pause(std::vector<float>* out, int32_t sr, float duration_ms) noexcept {
    const size_t count = static_cast<size_t>(sr * (duration_ms / 1000.0f));
    lipsync_.enqueue_viseme_cue(VisemeCue{0.0f, 0.0f, 0.0f, 0.15f, 0.0f, duration_ms / 1000.0f});
    out->insert(out->end(), count, 0.0f);
}

void VoicePipeline::synth_speech_phrase(std::vector<float>* out,
                                        int32_t sr,
                                        const std::string& text,
                                        const soul_vector_pod_t& soul,
                                        const std::vector<float>& style_vec,
                                        float base_pitch_hz,
                                        float effective_rate,
                                        bool question_rise) noexcept {
    if (text.empty()) return;
    const float phrase_sec = std::clamp((static_cast<float>(text.size()) * 0.048f) / effective_rate, 0.18f, 3.8f);
    lipsync_.enqueue_phoneme_cue(text.c_str(), phrase_sec);

    const size_t count = static_cast<size_t>(sr * phrase_sec);
    float style_warmth = style_vec.empty() ? 0.0f : std::clamp(style_vec[0] * 0.08f, -0.08f, 0.08f);
    float phase = 0.0f;
    for (size_t i = 0; i < count; ++i) {
        const float u = static_cast<float>(i) / static_cast<float>(std::max<size_t>(1, count));
        const float syll_env = 0.28f + 0.72f * std::abs(std::sin(u * static_cast<float>(std::max<size_t>(2, text.size() / 2)) * 3.14159f));
        const float edge_fade = std::min(1.0f, std::min(u * 18.0f, (1.0f - u) * 18.0f));
        const float contour = question_rise
            ? (1.0f + 0.16f * u * u)
            : (1.04f - 0.10f * u + 0.05f * std::sin(u * 9.0f) * (0.5f + 0.5f * soul.joy_playfulness));
        const float f0 = base_pitch_hz * (1.0f + style_warmth) * contour;
        phase += kTwoPi * f0 / static_cast<float>(sr);

        const float breath_mix = soul.breathiness_intimacy * 0.20f;
        const float voiced = 0.58f * std::sin(phase) +
                             0.24f * std::sin(phase * 2.0f) +
                             0.11f * std::sin(phase * 3.0f);
        const float aspirated = next_pink_noise(&noise_rng_, pink_b_) * (0.04f + breath_mix);
        out->push_back((voiced * 0.26f + aspirated) * syll_env * edge_fade);
    }
}

void VoicePipeline::apply_studio_mastering(std::vector<float>& samples,
                                           int32_t sample_rate,
                                           const soul_vector_pod_t& soul) noexcept {
    (void)sample_rate;
    const float makeup = 1.08f + soul.confidence_dominance * 0.06f;
    const float knee_thresh = 0.20f; // ~ -14 dBFS soft-knee compressor
    const size_t delay_len = room_delay_.size();
    const size_t tap_a = delay_len / 2; // ~11 ms micro-room reflection
    const size_t tap_b = delay_len - 1; // ~22 ms

    for (float& s : samples) {
        // 1. Warm low-mid presence shelf (+2.5 dB @ 220 Hz)
        float y = presence_shelf_.process(s);

        // 2. Dynamic de-esser @ 6.5 kHz
        const float sib = std::abs(de_esser_band_.process(y));
        if (sib > 0.11f) {
            y *= 1.0f - std::clamp((sib - 0.11f) * 2.2f, 0.0f, 0.42f);
        }

        // 3. Soft-knee compressor
        const float abs_y = std::abs(y);
        comp_env_ = (abs_y > comp_env_) ? (comp_env_ * 0.85f + abs_y * 0.15f)
                                        : (comp_env_ * 0.996f + abs_y * 0.004f);
        if (comp_env_ > knee_thresh) {
            const float over = comp_env_ - knee_thresh;
            const float gain_red = 1.0f / (1.0f + over * 2.5f);
            y *= gain_red;
        }
        y *= makeup;

        // 4. Tiny close-mic room ambience (-22 dB micro-reflection)
        if (delay_len > 2) {
            const float wet = (room_delay_[(room_cursor_ + delay_len - tap_a) % delay_len] * 0.6f +
                               room_delay_[(room_cursor_ + delay_len - tap_b) % delay_len] * 0.4f) * 0.08f;
            room_delay_[room_cursor_] = y;
            room_cursor_ = (room_cursor_ + 1) % delay_len;
            y += wet;
        }

        // Soft limiter ceiling
        s = std::tanh(y * 1.15f) * 0.92f;
    }
}

void VoicePipeline::emit_float_buffer(std::vector<float>& buf,
                                      int32_t sample_rate,
                                      const soul_vector_pod_t& soul,
                                      on_tts_pcm_chunk_fn pcm_cb) noexcept {
    if (buf.empty()) return;
    apply_studio_mastering(buf, sample_rate, soul);

    int16_t chunk[kLipSyncChunk]{};
    size_t offset = 0;
    while (offset < buf.size() && !stop_requested_.load()) {
        const size_t n = std::min<size_t>(kLipSyncChunk, buf.size() - offset);
        for (size_t i = 0; i < n; ++i) {
            chunk[i] = static_cast<int16_t>(std::clamp(buf[offset + i] * 32767.0f, -32767.0f, 32767.0f));
        }
        if (n < kLipSyncChunk) {
            std::memset(chunk + n, 0, (kLipSyncChunk - n) * sizeof(int16_t));
        }
        lipsync_.analyze_chunk(chunk, kLipSyncChunk, sample_rate);
        if (pcm_cb) pcm_cb(chunk, kLipSyncChunk, sample_rate);
        offset += n;
    }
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
        presence_shelf_.reset();
        de_esser_band_.reset();
        comp_env_ = 0.0f;
    }

    pin_current_thread(CoreCluster::PERFORMANCE_X1);
    speaking_.store(true);
    stop_requested_.store(false);
    lipsync_.clear_cues();

    const auto s = soul_.get_current();
    const auto style_vec = modulate_style_vector(s);

    // Dynamic prosody speed (0.82x .. 1.22x) + pitch modulation driven by 12-axis soul
    float emotion_rate = 1.0f + s.joy_playfulness * 0.08f + s.banter_mischief * 0.09f +
                         std::max(0.0f, s.aggression_heat) * 0.07f -
                         s.breathiness_intimacy * 0.14f - s.flirt_tease * 0.06f;
    emotion_rate = std::clamp(emotion_rate, 0.82f, 1.22f);
    const float effective_rate = std::clamp(cfg.speech_rate * emotion_rate, 0.82f, 1.22f);

    const float chest_shift = -s.breathiness_intimacy * 0.06f - s.warmth_affection * 0.03f;
    const float playful_shift = s.joy_playfulness * 0.06f + s.curiosity_intrigue * 0.05f + s.sarcasm_sass * 0.03f;
    const float base_pitch_hz = 208.0f * (1.0f + cfg.pitch_shift + chest_shift + playful_shift);

    const auto segments = parse_vocal_segments(utf8_text, s);
    std::vector<float> pcm_f32;
    pcm_f32.reserve(static_cast<size_t>(kSampleRate * 2.5f));

    for (const auto& seg : segments) {
        if (stop_requested_.load()) break;
        switch (seg.type) {
            case VocalTagType::INHALE:
                synth_inhale(&pcm_f32, kSampleRate, 90.0f + s.breathiness_intimacy * 50.0f, s.breathiness_intimacy);
                break;
            case VocalTagType::SIGH:
                synth_sigh(&pcm_f32, kSampleRate, s.breathiness_intimacy);
                break;
            case VocalTagType::CHUCKLE:
                synth_chuckle(&pcm_f32, kSampleRate, base_pitch_hz);
                break;
            case VocalTagType::GASP:
                synth_gasp(&pcm_f32, kSampleRate, s.breathiness_intimacy);
                break;
            case VocalTagType::INTRIGUE_OOO:
                synth_intrigue_ooo(&pcm_f32, kSampleRate, base_pitch_hz, s.breathiness_intimacy);
                break;
            case VocalTagType::HMM:
                synth_hmm_or_ugh(&pcm_f32, kSampleRate, base_pitch_hz, false);
                break;
            case VocalTagType::UGH:
                synth_hmm_or_ugh(&pcm_f32, kSampleRate, base_pitch_hz, true);
                break;
            case VocalTagType::PAUSE_SHORT:
                synth_pause(&pcm_f32, kSampleRate, 120.0f);
                break;
            case VocalTagType::PAUSE_DRAMATIC:
                synth_pause(&pcm_f32, kSampleRate, 320.0f);
                break;
            case VocalTagType::SPEECH: {
                const bool question_rise = seg.text.find('?') != std::string::npos || s.curiosity_intrigue > 0.65f;
                synth_speech_phrase(&pcm_f32, kSampleRate, seg.text, s, style_vec, base_pitch_hz, effective_rate, question_rise);
                break;
            }
        }
    }

    emit_float_buffer(pcm_f32, kSampleRate, s, pcm_cb);
    speaking_.store(false);
    return IZANAMI_OK;
}

void VoicePipeline::stop_speaking() noexcept {
    stop_requested_.store(true);
    speaking_.store(false);
    lipsync_.clear_cues();
}

bool VoicePipeline::is_speaking() const noexcept {
    return speaking_.load();
}

} // namespace izanami
