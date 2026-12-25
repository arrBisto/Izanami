#pragma once
#include "izanami_c_abi.h"
#include <cstdint>
#include <mutex>
#include <string>

namespace izanami {

class SoulMatrix {
public:
    SoulMatrix() noexcept;

    int32_t set_baseline(const soul_vector_pod_t& baseline) noexcept;
    soul_vector_pod_t get_baseline() const noexcept;
    soul_vector_pod_t get_current() const noexcept;

    // Adjusts active vector dynamically when mirror_user_energy is enabled.
    soul_vector_pod_t on_user_utterance(const char* utf8_prompt) noexcept;

    // Compact immutable-kernel-safe telemetry line injected into SLOT_2_BLUEPRINT.
    std::string format_slot2_telemetry() const noexcept;

private:
    static float clamp_unit(float v) noexcept;
    mutable std::mutex mutex_;
    soul_vector_pod_t baseline_{};
    soul_vector_pod_t active_{};
};

} // namespace izanami
