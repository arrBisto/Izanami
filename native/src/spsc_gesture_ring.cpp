#include "spsc_gesture_ring.hpp"
#include <cstring>

namespace izanami {

namespace {

uint32_t floor_power_of_two(uint32_t n) noexcept {
    if (n < 2U) return 0U;
    uint32_t p = 1U;
    while ((p << 1U) != 0U && (p << 1U) <= n) {
        p <<= 1U;
    }
    return p;
}

} // namespace

int32_t SpscGestureRing::bind_shared_buffer(void* direct_ptr, size_t capacity_bytes) noexcept {
    if (!direct_ptr || capacity_bytes < sizeof(GestureRingHeader) + sizeof(GestureRingSlot) * 16U) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    const size_t avail_bytes = capacity_bytes - sizeof(GestureRingHeader);
    const uint32_t max_slots = static_cast<uint32_t>(avail_bytes / sizeof(GestureRingSlot));
    const uint32_t cap = floor_power_of_two(max_slots);
    if (cap < 16U) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    auto* base = static_cast<uint8_t*>(direct_ptr);
    auto* hdr = reinterpret_cast<GestureRingHeader*>(base);
    auto* slots = reinterpret_cast<GestureRingSlot*>(base + sizeof(GestureRingHeader));

    if (hdr->magic != kMagic || hdr->capacity != cap) {
        std::memset(base, 0, sizeof(GestureRingHeader) + static_cast<size_t>(cap) * sizeof(GestureRingSlot));
        hdr->magic = kMagic;
        hdr->capacity = cap;
        hdr->write_idx.store(0U, std::memory_order_release);
        hdr->read_idx.store(0U, std::memory_order_release);
    }

    header_ = hdr;
    slots_ = slots;
    slot_mask_ = cap - 1U;
    return IZANAMI_OK;
}

bool SpscGestureRing::is_bound() const noexcept {
    return header_ != nullptr && slots_ != nullptr && slot_mask_ != 0U;
}

bool SpscGestureRing::push(const agent_action_pod_t& action) noexcept {
    if (!is_bound()) return false;
    const uint32_t w = header_->write_idx.load(std::memory_order_relaxed);
    const uint32_t r = header_->read_idx.load(std::memory_order_acquire);
    if ((w - r) >= header_->capacity) {
        return false; // Ring full — drop cleanly without blocking UI thread
    }
    GestureRingSlot& slot = slots_[w & slot_mask_];
    slot.action_type = static_cast<int32_t>(action.type);
    slot.x1 = action.x1;
    slot.y1 = action.y1;
    slot.x2 = action.x2;
    slot.y2 = action.y2;
    slot.duration_ms = action.duration_ms;
    slot.seq = next_seq_++;
    slot.flags = 0U;
    header_->write_idx.store(w + 1U, std::memory_order_release);
    return true;
}

bool SpscGestureRing::pop(GestureRingSlot* out_slot) noexcept {
    if (!is_bound() || !out_slot) return false;
    const uint32_t r = header_->read_idx.load(std::memory_order_relaxed);
    const uint32_t w = header_->write_idx.load(std::memory_order_acquire);
    if (r == w) {
        return false; // Empty
    }
    *out_slot = slots_[r & slot_mask_];
    header_->read_idx.store(r + 1U, std::memory_order_release);
    return true;
}

uint32_t SpscGestureRing::capacity() const noexcept {
    return is_bound() ? header_->capacity : 0U;
}

} // namespace izanami
