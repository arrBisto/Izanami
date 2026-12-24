#include "gotcha_guard.hpp"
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

GotchaGuard::GotchaGuard(SparseMmapArena& arena) noexcept : arena_(arena) {}

void GotchaGuard::load_from_arena() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    records_.clear();
    const size_t n = arena_.entry_count();
    for (size_t i = 0; i < n; ++i) {
        const std::string raw = arena_.read_entry(i);
        const size_t sep = raw.find('\x1f');
        if (sep == std::string::npos) continue;
        PackedIndexEntry idx{};
        arena_.read_index(i, &idx);
        GotchaRecord rec;
        rec.id = idx.id > 0 ? idx.id : next_id_++;
        next_id_ = std::max(next_id_, rec.id + 1);
        rec.timestamp_ms = idx.timestamp_ms;
        rec.signature = raw.substr(0, sep);
        rec.avoidance_rule = raw.substr(sep + 1);
        rec.hash = SparseMmapArena::compute_simhash(rec.signature);
        records_.push_back(std::move(rec));
    }
}

int32_t GotchaGuard::add_rule(const char* signature, const char* avoidance_rule) noexcept {
    if (!signature || !avoidance_rule || signature[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    const std::string sig(signature);
    const std::string rule(avoidance_rule);
    const uint32_t id = arena_.append(sig + "\x1f" + rule, 1);

    GotchaRecord rec;
    rec.id = id > 0 ? id : next_id_++;
    next_id_ = std::max(next_id_, rec.id + 1);
    rec.timestamp_ms = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
    rec.signature = sig;
    rec.avoidance_rule = rule;
    rec.hash = SparseMmapArena::compute_simhash(sig);
    records_.push_back(std::move(rec));
    return IZANAMI_OK;
}

int32_t GotchaGuard::delete_rule(uint32_t gotcha_id) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    auto it = std::remove_if(records_.begin(), records_.end(),
                             [gotcha_id](const GotchaRecord& r) { return r.id == gotcha_id; });
    if (it == records_.end()) return IZANAMI_ERR_INVALID_ARG;
    records_.erase(it, records_.end());
    return IZANAMI_OK;
}

int32_t GotchaGuard::list_json(char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::string json = "[";
    for (size_t i = 0; i < records_.size(); ++i) {
        if (i > 0) json.push_back(',');
        char num[64];
        std::snprintf(num, sizeof(num), "%u,\"timestamp_ms\":%llu",
                      records_[i].id, static_cast<unsigned long long>(records_[i].timestamp_ms));
        json += "{\"entry_id\":" + std::string(num) +
                ",\"trigger_signature\":\"" + escape_json(records_[i].signature) +
                "\",\"lesson_payload\":\"" + escape_json(records_[i].avoidance_rule) + "\"}";
    }
    json.push_back(']');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

bool GotchaGuard::check_preflight(const std::string& foreground_pkg,
                                  const std::string& current_goal,
                                  const std::string& proposed_action,
                                  std::string* out_warning_line) const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (records_.empty()) return false;
    const SimHash256 probe = SparseMmapArena::compute_simhash(foreground_pkg + " " + current_goal + " " + proposed_action);
    uint32_t best_dist = 256;
    size_t best_idx = 0;
    for (size_t i = 0; i < records_.size(); ++i) {
        const uint32_t d = SparseMmapArena::hamming_distance(probe, records_[i].hash);
        if (d < best_dist) {
            best_dist = d;
            best_idx = i;
        }
    }
    if (best_dist <= kHammingThreshold) {
        if (out_warning_line) {
            *out_warning_line = "[UNIVERSAL GOTCHA WARNING: " + records_[best_idx].avoidance_rule + "]";
        }
        return true;
    }
    return false;
}

} // namespace izanami
