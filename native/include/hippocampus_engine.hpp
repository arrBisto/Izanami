#pragma once
#include "exclusive_scheduler.hpp"
#include "gotcha_guard.hpp"
#include "memory_arenas.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct SkillRecord {
    uint32_t id = 0;
    uint64_t timestamp_ms = 0;
    float confidence = 0.25f;
    uint32_t hit_count = 1;
    bool promoted = false;
    std::string trigger_signature;
    std::string lesson_payload;
};

class HippocampusEngine {
public:
    static constexpr float kPromotionThreshold = 0.75f;

    HippocampusEngine(SparseMmapArena& longterm_arena,
                      GotchaGuard& gotchas,
                      ExclusiveScheduler& scheduler) noexcept;

    void observe_task_settled(const std::string& trigger_signature,
                              const std::string& action_sequence,
                              bool succeeded) noexcept;

    int32_t consolidate_now() noexcept;
    int32_t list_skills_json(char* out_json_buf, size_t buf_len) const noexcept;

private:
    SparseMmapArena& longterm_arena_;
    GotchaGuard& gotchas_;
    ExclusiveScheduler& scheduler_;
    mutable std::mutex mutex_;
    std::vector<SkillRecord> instincts_;
    uint32_t next_id_ = 1;
};

} // namespace izanami
