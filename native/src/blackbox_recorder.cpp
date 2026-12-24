#include "blackbox_recorder.hpp"

#include <algorithm>
#include <atomic>
#include <chrono>
#include <csignal>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <fstream>
#include <unistd.h>

namespace izanami {

namespace {
char g_fault_path[512]{};
char g_active_fiber[128]{};
char g_event_ring[10][64]{};
std::atomic<uint32_t> g_event_idx{0};

struct FaultRecord {
    int32_t signal_num;
    char fiber[128];
    char events[10][64];
};

void async_safe_signal_handler(int sig) noexcept {
    const int fd = open(g_fault_path, O_WRONLY | O_CREAT | O_TRUNC, 0600);
    if (fd >= 0) {
        FaultRecord rec{};
        rec.signal_num = sig;
        std::memcpy(rec.fiber, g_active_fiber, sizeof(rec.fiber));
        std::memcpy(rec.events, g_event_ring, sizeof(rec.events));
        write(fd, &rec, sizeof(rec));
        fsync(fd);
        close(fd);
    }
    _exit(128 + sig);
}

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

void BlackBoxRecorder::init(const std::string& workspace_dir, MemoryArenas* arenas) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    workspace_dir_ = workspace_dir;
    arenas_ = arenas;
    fault_path_ = workspace_dir + "/blackbox_fault.bin";
    quarantine_path_ = workspace_dir + "/quarantine.idx";
    std::strncpy(g_fault_path, fault_path_.c_str(), sizeof(g_fault_path) - 1);
    std::strncpy(g_active_fiber, "system.boot", sizeof(g_active_fiber) - 1);

    std::ifstream qin(quarantine_path_);
    std::string line;
    while (std::getline(qin, line)) {
        if (!line.empty()) quarantined_fibers_.push_back(line);
    }
}

void BlackBoxRecorder::install_signal_handlers() noexcept {
    struct sigaction sa{};
    sa.sa_handler = async_safe_signal_handler;
    sigemptyset(&sa.sa_mask);
    sa.sa_flags = 0;
    sigaction(SIGSEGV, &sa, nullptr);
    sigaction(SIGABRT, &sa, nullptr);
    sigaction(SIGBUS, &sa, nullptr);
    sigaction(SIGFPE, &sa, nullptr);
}

void BlackBoxRecorder::record_event_key(const char* event_key) noexcept {
    if (!event_key) return;
    const uint32_t slot = g_event_idx.fetch_add(1) % 10;
    std::strncpy(g_event_ring[slot], event_key, sizeof(g_event_ring[slot]) - 1);
    g_event_ring[slot][sizeof(g_event_ring[slot]) - 1] = '\0';
}

void BlackBoxRecorder::set_active_fiber(const char* fiber_id) noexcept {
    if (!fiber_id) return;
    std::strncpy(g_active_fiber, fiber_id, sizeof(g_active_fiber) - 1);
    g_active_fiber[sizeof(g_active_fiber) - 1] = '\0';
}

void BlackBoxRecorder::set_page0_snapshot(const std::string& markdown) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    current_page0_ = markdown;
}

bool BlackBoxRecorder::run_boot_self_heal(std::string* out_quarantined_fiber,
                                          std::string* out_crash_summary) noexcept {
    const int fd = open(fault_path_.c_str(), O_RDONLY);
    if (fd < 0) return false;

    FaultRecord rec{};
    const ssize_t r = read(fd, &rec, sizeof(rec));
    close(fd);
    unlink(fault_path_.c_str());

    if (r != static_cast<ssize_t>(sizeof(rec))) return false;

    const std::string culprit(rec.fiber);
    std::string json = "{\"recovered\":true,\"signal\":" + std::to_string(rec.signal_num) +
                       ",\"fiber\":\"" + escape_json(culprit) + "\",\"events\":[";
    bool first = true;
    for (int i = 0; i < 10; ++i) {
        if (rec.events[i][0] == '\0') continue;
        if (!first) json.push_back(',');
        first = false;
        json += "\"" + escape_json(rec.events[i]) + "\"";
    }
    json += "]}";

    {
        std::lock_guard<std::mutex> lock(mutex_);
        last_crash_json_ = json;
        if (!culprit.empty() &&
            std::find(quarantined_fibers_.begin(), quarantined_fibers_.end(), culprit) == quarantined_fibers_.end()) {
            quarantined_fibers_.push_back(culprit);
            std::ofstream qout(quarantine_path_, std::ios::app);
            if (qout) qout << culprit << "\n";
        }
    }

    if (out_quarantined_fiber) *out_quarantined_fiber = culprit;
    if (out_crash_summary) *out_crash_summary = "Recovered from signal " + std::to_string(rec.signal_num) + " in " + culprit;
    return true;
}

uint64_t BlackBoxRecorder::create_checkpoint(const char* reason, bool is_crash_recovery) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    CheckpointRecord cp;
    cp.checkpoint_id = next_checkpoint_id_++;
    cp.timestamp_ms = static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
    cp.trigger_reason = reason ? reason : "manual";
    cp.active_fiber_id = g_active_fiber;
    cp.longterm_entries = arenas_ ? arenas_->longterm.entry_count() : 0;
    cp.gotcha_entries = arenas_ ? arenas_->gotchas.entry_count() : 0;
    cp.page0_snapshot = current_page0_;
    cp.is_crash_recovery = is_crash_recovery;
    checkpoints_.push_back(cp);
    if (checkpoints_.size() > 64) checkpoints_.erase(checkpoints_.begin());
    return cp.checkpoint_id;
}

int32_t BlackBoxRecorder::rollback(uint64_t checkpoint_id, std::string* out_restored_page0) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    for (const auto& cp : checkpoints_) {
        if (cp.checkpoint_id == checkpoint_id) {
            if (arenas_) {
                arenas_->longterm.truncate_to(cp.longterm_entries);
                arenas_->gotchas.truncate_to(cp.gotcha_entries);
            }
            current_page0_ = cp.page0_snapshot;
            if (out_restored_page0) *out_restored_page0 = current_page0_;
            return IZANAMI_OK;
        }
    }
    return IZANAMI_ERR_INVALID_ARG;
}

int32_t BlackBoxRecorder::list_checkpoints_json(char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::string json = "[";
    for (size_t i = 0; i < checkpoints_.size(); ++i) {
        if (i > 0) json.push_back(',');
        const auto& cp = checkpoints_[i];
        char hdr[128];
        std::snprintf(hdr, sizeof(hdr), "%llu,\"timestamp_ms\":%llu,\"is_crash_recovery\":%s",
                      static_cast<unsigned long long>(cp.checkpoint_id),
                      static_cast<unsigned long long>(cp.timestamp_ms),
                      cp.is_crash_recovery ? "true" : "false");
        json += "{\"checkpoint_id\":" + std::string(hdr) +
                ",\"trigger_reason\":\"" + escape_json(cp.trigger_reason) +
                "\",\"active_fiber_id\":\"" + escape_json(cp.active_fiber_id) + "\"}";
    }
    json.push_back(']');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

int32_t BlackBoxRecorder::get_last_crash_report_json(char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    const std::string& src = last_crash_json_.empty() ? std::string("{\"recovered\":false}") : last_crash_json_;
    const size_t n = std::min(src.size(), buf_len - 1);
    std::memcpy(out_json_buf, src.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

bool BlackBoxRecorder::is_fiber_quarantined(const std::string& fiber_id) const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return std::find(quarantined_fibers_.begin(), quarantined_fibers_.end(), fiber_id) != quarantined_fibers_.end();
}

} // namespace izanami
