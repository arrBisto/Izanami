#pragma once
#include "izanami_c_abi.h"
#include <cstdint>
#include <mutex>
#include <string>

namespace izanami {

struct SoulStateMmapHeader {
    uint64_t magic;
    uint32_t version;
    uint32_t reserved;
    uint64_t last_update_ms;
    soul_vector_pod_t baseline;
    soul_vector_pod_t active;
};

class SoulMatrix {
public:
    SoulMatrix() noexcept;
    ~SoulMatrix() noexcept;

    bool init(const std::string& workspace_dir) noexcept;
    void shutdown() noexcept;

    int32_t set_baseline(const soul_vector_pod_t& baseline) noexcept;
    soul_vector_pod_t get_baseline() const noexcept;
    soul_vector_pod_t get_current() const noexcept;

    // Decays active state toward baseline with smooth exponential damping.
    void apply_decay(float dt_sec) noexcept;

    // Adjusts active 12-axis vector dynamically with momentum when mirror_user_energy is enabled.
    soul_vector_pod_t on_user_utterance(const char* utf8_prompt) noexcept;

    // Compact immutable-kernel-safe 1-line directive injected into SLOT_2_BLUEPRINT.
    std::string format_slot2_telemetry() const noexcept;

private:
    static float clamp_bipolar(float v) noexcept;
    static float clamp_unipolar(float v) noexcept;
    static soul_vector_pod_t sanitize(const soul_vector_pod_t& s) noexcept;
    static uint64_t now_epoch_ms() noexcept;
    void persist_locked() noexcept;
    void decay_locked(float dt_sec) noexcept;

    mutable std::mutex mutex_;
    int mmap_fd_ = -1;
    SoulStateMmapHeader* mapped_ = nullptr;
    uint64_t last_update_ms_ = 0;
    soul_vector_pod_t baseline_{};
    soul_vector_pod_t active_{};
    soul_vector_pod_t momentum_{};
};

} // namespace izanami
