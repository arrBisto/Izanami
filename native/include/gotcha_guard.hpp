#pragma once
#include "memory_arenas.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct GotchaRecord {
    uint32_t id = 0;
    uint64_t timestamp_ms = 0;
    std::string signature;
    std::string avoidance_rule;
    SimHash256 hash{};
};

class GotchaGuard {
public:
    static constexpr uint32_t kHammingThreshold = 68;

    explicit GotchaGuard(SparseMmapArena& arena) noexcept;
    void load_from_arena() noexcept;

    int32_t add_rule(const char* signature, const char* avoidance_rule) noexcept;
    int32_t delete_rule(uint32_t gotcha_id) noexcept;
    int32_t list_json(char* out_json_buf, size_t buf_len) const noexcept;

    // Preflight hook: scans gotchas.sim in < 0.2ms.
    bool check_preflight(const std::string& foreground_pkg,
                         const std::string& current_goal,
                         const std::string& proposed_action,
                         std::string* out_warning_line) const noexcept;

private:
    SparseMmapArena& arena_;
    mutable std::mutex mutex_;
    std::vector<GotchaRecord> records_;
    uint32_t next_id_ = 1;
};

} // namespace izanami
