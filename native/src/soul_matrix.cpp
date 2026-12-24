#include "soul_matrix.hpp"

#include <algorithm>
#include <cctype>
#include <cstdio>

namespace izanami {

SoulMatrix::SoulMatrix() noexcept {
    baseline_.valence = 0.35f;
    baseline_.edge = 0.45f;
    baseline_.humor = 0.50f;
    baseline_.intensity = 0.20f;
    baseline_.uncensored_enabled = true;
    baseline_.mirror_user_energy = true;
    active_ = baseline_;
}

float SoulMatrix::clamp_unit(float v) noexcept {
    return std::clamp(v, -1.0f, 1.0f);
}

int32_t SoulMatrix::set_baseline(const soul_vector_pod_t& baseline) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    baseline_.valence = clamp_unit(baseline.valence);
    baseline_.edge = clamp_unit(baseline.edge);
    baseline_.humor = clamp_unit(baseline.humor);
    baseline_.intensity = clamp_unit(baseline.intensity);
    baseline_.uncensored_enabled = baseline.uncensored_enabled;
    baseline_.mirror_user_energy = baseline.mirror_user_energy;
    active_ = baseline_;
    return IZANAMI_OK;
}

soul_vector_pod_t SoulMatrix::get_baseline() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return baseline_;
}

soul_vector_pod_t SoulMatrix::get_current() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return active_;
}

soul_vector_pod_t SoulMatrix::on_user_utterance(const char* utf8_prompt) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!baseline_.mirror_user_energy || !utf8_prompt || utf8_prompt[0] == '\0') {
        active_ = baseline_;
        return active_;
    }

    std::string lower;
    int exclamations = 0;
    int questions = 0;
    int caps = 0;
    int alpha = 0;
    for (const char* p = utf8_prompt; *p != '\0'; ++p) {
        const unsigned char ch = static_cast<unsigned char>(*p);
        if (ch == '!') ++exclamations;
        if (ch == '?') ++questions;
        if (std::isalpha(ch)) {
            ++alpha;
            if (std::isupper(ch)) ++caps;
        }
        lower.push_back(static_cast<char>(std::tolower(ch)));
    }

    soul_vector_pod_t next = baseline_;
    const float caps_ratio = alpha > 4 ? static_cast<float>(caps) / static_cast<float>(alpha) : 0.0f;

    if (caps_ratio > 0.45f || exclamations >= 2) {
        next.intensity = clamp_unit(next.intensity + 0.35f);
        next.edge = clamp_unit(next.edge + 0.25f);
    }
    if (lower.find("haha") != std::string::npos || lower.find("lol") != std::string::npos ||
        lower.find("roast") != std::string::npos || lower.find("jk") != std::string::npos) {
        next.valence = clamp_unit(next.valence + 0.30f);
        next.humor = clamp_unit(next.humor + 0.30f);
    }
    if (lower.find("flirt") != std::string::npos || lower.find("cute") != std::string::npos ||
        lower.find("hey babe") != std::string::npos || lower.find("miss you") != std::string::npos) {
        next.valence = clamp_unit(next.valence + 0.25f);
        next.edge = clamp_unit(next.edge - 0.40f);
    }
    if (lower.find("damn") != std::string::npos || lower.find("hell") != std::string::npos ||
        lower.find("wtf") != std::string::npos || lower.find("shut up") != std::string::npos) {
        next.intensity = clamp_unit(next.intensity + 0.40f);
        next.edge = clamp_unit(next.edge + 0.35f);
        next.humor = clamp_unit(next.humor + 0.20f);
    }
    if (lower.find("sad") != std::string::npos || lower.find("tired") != std::string::npos ||
        lower.find("rough day") != std::string::npos) {
        next.valence = clamp_unit(next.valence - 0.30f);
        next.intensity = clamp_unit(next.intensity - 0.30f);
    }
    if (questions > 0 && lower.find("derive") != std::string::npos) {
        next.intensity = clamp_unit(-0.35f);
    }

    active_ = next;
    return active_;
}

std::string SoulMatrix::format_slot2_telemetry() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    char buf[160];
    std::snprintf(buf, sizeof(buf),
                  "[SOUL: val=%.2f, edge=%.2f, humor=%.2f, heat=%.2f, uncensored=%d]",
                  active_.valence, active_.edge, active_.humor, active_.intensity,
                  active_.uncensored_enabled ? 1 : 0);
    return std::string(buf);
}

} // namespace izanami
