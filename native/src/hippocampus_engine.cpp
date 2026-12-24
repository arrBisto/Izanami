#include "hippocampus_engine.hpp"
#include "hw_affinity.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstring>

namespace izanami {

namespace {
std::string escape_json(const std::string& s) noexcept {
    std::string out;
    for (char c : s) {
        if (c == '"' || c == '\\') { out.push_back('\\'); out.push_back(c); }
        else if (c == '\n') out += "\\n";
        else out.push_back(c);
    }
    return out;
}
} // namespace

HippocampusEngine::HippocampusEngine(SparseMmapArena& longterm_arena,
                                     GotchaGuard& gotchas,
                                     ExclusiveScheduler& scheduler) noexcept
    : longterm_arena_(longterm_arena), gotchas_(gotchas), scheduler_(scheduler) {}

void HippocampusEngine::observe_task_settled(const std::string& trigger_signature,
                                             const std::string& action_sequence,
                                             bool succeeded) noexcept {
    pin_current_thread(CoreCluster::EFFICIENCY_A55);
    if (!succeeded) {
        gotchas_.add_rule(trigger_signature.c_str(),
                          ("Avoid failing sequence: " + action_sequence).c_str());
        return;
    }

    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& rec : instincts_) {
        if (rec.trigger_signature == trigger_signature) {
            rec.hit_count++;
            rec.confidence = std::min(1.0f, rec.confidence + 0.25f);
            rec.lesson_payload = action_sequence;
            if (!rec.promoted && rec.confidence >= kPromotionThreshold) {
                rec.promoted = true;
                longterm_arena_.append(rec.trigger_signature + "\x1f" + rec.lesson_payload, 2);
            }
            return;
        }
    }

    SkillRecord rec;
    rec.id = next_id_++;
    rec.timestamp_ms = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
    rec.confidence = 0.35f;
    rec.hit_count = 1;
    rec.promoted = false;
    rec.trigger_signature = trigger_signature;
    rec.lesson_payload = action_sequence;
    instincts_.push_back(std::move(rec));
}

int32_t HippocampusEngine::consolidate_now() noexcept {
    pin_current_thread(CoreCluster::EFFICIENCY_A55);
    std::lock_guard<std::mutex> lock(mutex_);
    const bool can_embed = !scheduler_.is_busy();
    for (auto& rec : instincts_) {
        if (rec.hit_count >= 2 && rec.confidence < kPromotionThreshold) {
            rec.confidence = std::min(1.0f, rec.confidence + 0.20f);
        }
        if (!rec.promoted && rec.confidence >= kPromotionThreshold) {
            rec.promoted = true;
            if (can_embed) {
                float vec[384]{};
                const SimHash256 h = SparseMmapArena::compute_simhash(rec.trigger_signature);
                for (size_t i = 0; i < 384; ++i) {
                    vec[i] = ((h.bytes[(i >> 3) & 31] >> (i & 7)) & 1u) ? 0.051f : -0.051f;
                }
                longterm_arena_.append(rec.trigger_signature + "\x1f" + rec.lesson_payload, 2, vec);
            } else {
                longterm_arena_.append(rec.trigger_signature + "\x1f" + rec.lesson_payload, 2);
            }
        }
    }
    return IZANAMI_OK;
}

int32_t HippocampusEngine::list_skills_json(char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::string json = "[";
    for (size_t i = 0; i < instincts_.size(); ++i) {
        if (i > 0) json.push_back(',');
        char num[128];
        std::snprintf(num, sizeof(num), "%u,\"timestamp_ms\":%llu,\"confidence_score\":%.2f,\"promoted\":%s,\"hits\":%u",
                      instincts_[i].id,
                      static_cast<unsigned long long>(instincts_[i].timestamp_ms),
                      instincts_[i].confidence,
                      instincts_[i].promoted ? "true" : "false",
                      instincts_[i].hit_count);
        json += "{\"entry_id\":" + std::string(num) +
                ",\"trigger_signature\":\"" + escape_json(instincts_[i].trigger_signature) +
                "\",\"lesson_payload\":\"" + escape_json(instincts_[i].lesson_payload) + "\"}";
    }
    json.push_back(']');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

} // namespace izanami
