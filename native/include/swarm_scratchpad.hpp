#pragma once
#include "memory_arenas.hpp"
#include <cstddef>
#include <cstdint>
#include <shared_mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace izanami {

struct ScratchPadEntry {
    uint64_t id = 0;
    uint64_t timestamp_ms = 0;
    std::string channel;
    std::string author_fiber;
    std::string note;
};

class SwarmScratchPad {
public:
    explicit SwarmScratchPad(SparseMmapArena& arena) noexcept;

    int32_t post(const char* channel, const char* author_fiber, const char* utf8_note) noexcept;
    int32_t read_json(const char* channel, char* out_json_buf, size_t buf_len) const noexcept;
    int32_t clear_channel(const char* channel) noexcept;
    void on_task_settled() noexcept;

    std::string build_slot3_swap_frame() const noexcept;

private:
    static bool is_valid_channel(const std::string& ch) noexcept;

    SparseMmapArena& arena_;
    mutable std::shared_mutex mutex_;
    std::unordered_map<std::string, std::vector<ScratchPadEntry>> channels_;
    uint64_t next_id_ = 1;
};

} // namespace izanami
