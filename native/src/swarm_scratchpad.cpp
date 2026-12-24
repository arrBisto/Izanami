#include "swarm_scratchpad.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <mutex>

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

SwarmScratchPad::SwarmScratchPad(SparseMmapArena& arena) noexcept : arena_(arena) {}

bool SwarmScratchPad::is_valid_channel(const std::string& ch) noexcept {
    return ch == "vision" || ch == "math" || ch == "proot" || ch == "swarm_handoff" || ch == "user_notes";
}

int32_t SwarmScratchPad::post(const char* channel, const char* author_fiber, const char* utf8_note) noexcept {
    if (!channel || !utf8_note) return IZANAMI_ERR_INVALID_ARG;
    const std::string ch(channel);
    if (!is_valid_channel(ch)) return IZANAMI_ERR_INVALID_ARG;

    const std::string author = author_fiber ? author_fiber : "system";
    const std::string note(utf8_note);
    arena_.append(ch + "|" + author + "|" + note, 0);

    std::unique_lock<std::shared_mutex> lock(mutex_);
    ScratchPadEntry e;
    e.id = next_id_++;
    e.timestamp_ms = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
    e.channel = ch;
    e.author_fiber = author;
    e.note = note;
    auto& vec = channels_[ch];
    vec.push_back(std::move(e));
    if (vec.size() > 128) vec.erase(vec.begin());
    return IZANAMI_OK;
}

int32_t SwarmScratchPad::read_json(const char* channel, char* out_json_buf, size_t buf_len) const noexcept {
    if (!channel || !out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    const std::string ch(channel);

    std::shared_lock<std::shared_mutex> lock(mutex_);
    std::string json = "[";
    auto it = channels_.find(ch);
    if (it != channels_.end()) {
        for (size_t i = 0; i < it->second.size(); ++i) {
            if (i > 0) json.push_back(',');
            const auto& e = it->second[i];
            char hdr[96];
            std::snprintf(hdr, sizeof(hdr), "%llu,\"timestamp_ms\":%llu",
                          static_cast<unsigned long long>(e.id),
                          static_cast<unsigned long long>(e.timestamp_ms));
            json += "{\"id\":" + std::string(hdr) +
                    ",\"channel\":\"" + escape_json(e.channel) +
                    "\",\"author_fiber\":\"" + escape_json(e.author_fiber) +
                    "\",\"note\":\"" + escape_json(e.note) + "\"}";
        }
    }
    json.push_back(']');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

int32_t SwarmScratchPad::clear_channel(const char* channel) noexcept {
    if (!channel) return IZANAMI_ERR_INVALID_ARG;
    std::unique_lock<std::shared_mutex> lock(mutex_);
    channels_[channel].clear();
    return IZANAMI_OK;
}

void SwarmScratchPad::on_task_settled() noexcept {
    std::unique_lock<std::shared_mutex> lock(mutex_);
    channels_["vision"].clear();
    channels_["math"].clear();
    channels_["proot"].clear();
    channels_["swarm_handoff"].clear();
}

std::string SwarmScratchPad::build_slot3_swap_frame() const noexcept {
    std::shared_lock<std::shared_mutex> lock(mutex_);
    std::string out;
    const char* order[] = {"user_notes", "vision", "math", "proot", "swarm_handoff"};
    for (const char* ch : order) {
        auto it = channels_.find(ch);
        if (it == channels_.end() || it->second.empty()) continue;
        out += "[SCRATCH:" + std::string(ch) + "] ";
        const size_t start = it->second.size() > 3 ? it->second.size() - 3 : 0;
        for (size_t i = start; i < it->second.size(); ++i) {
            out += it->second[i].note + " | ";
        }
        out.push_back('\n');
    }
    return out;
}

} // namespace izanami
