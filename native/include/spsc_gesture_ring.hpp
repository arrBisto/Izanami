#pragma once
#include "izanami_c_abi.h"
#include <atomic>
#include <cstddef>
#include <cstdint>

namespace izanami {

// POD slot stored inside the shared DirectByteBuffer ring (exactly 32 bytes, little-endian)
struct GestureRingSlot {
    int32_t action_type; // agent_action_type_t
    float x1;
    float y1;
    float x2;
    float y2;
    int32_t duration_ms;
    uint32_t seq;
    uint32_t flags;
};

static_assert(sizeof(GestureRingSlot) == 32, "GestureRingSlot must remain 32 bytes for JNI/Kotlin parity");

// Shared header at offset 0 of DirectByteBuffer (64 bytes, cache-line aligned)
struct GestureRingHeader {
    uint32_t magic;       // 0x495A5247 ('IZRG')
    uint32_t capacity;    // power-of-two slot count
    std::atomic<uint32_t> write_idx;
    std::atomic<uint32_t> read_idx;
    uint32_t reserved[12];
};

static_assert(sizeof(GestureRingHeader) == 64, "GestureRingHeader must remain 64 bytes");

class SpscGestureRing {
public:
    static constexpr uint32_t kMagic = 0x495A5247U;
    static constexpr uint32_t kDefaultSlots = 256U;

    SpscGestureRing() noexcept = default;
    ~SpscGestureRing() noexcept = default;

    SpscGestureRing(const SpscGestureRing&) = delete;
    SpscGestureRing& operator=(const SpscGestureRing&) = delete;

    int32_t bind_shared_buffer(void* direct_ptr, size_t capacity_bytes) noexcept;
    bool is_bound() const noexcept;
    bool push(const agent_action_pod_t& action) noexcept;
    bool pop(GestureRingSlot* out_slot) noexcept;
    uint32_t capacity() const noexcept;

private:
    GestureRingHeader* header_ = nullptr;
    GestureRingSlot* slots_ = nullptr;
    uint32_t slot_mask_ = 0;
    uint32_t next_seq_ = 1;
};

} // namespace izanami
