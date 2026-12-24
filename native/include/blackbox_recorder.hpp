#pragma once
#include "izanami_c_abi.h"
#include "memory_arenas.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct CheckpointRecord {
    uint64_t checkpoint_id = 0;
    uint64_t timestamp_ms = 0;
    std::string trigger_reason;
    std::string active_fiber_id;
    size_t longterm_entries = 0;
    size_t gotcha_entries = 0;
    std::string page0_snapshot;
    bool is_crash_recovery = false;
};

class BlackBoxRecorder {
public:
    BlackBoxRecorder() noexcept = default;

    void init(const std::string& workspace_dir, MemoryArenas* arenas) noexcept;
    void install_signal_handlers() noexcept;
    void record_event_key(const char* event_key) noexcept;
    void set_active_fiber(const char* fiber_id) noexcept;
    void set_page0_snapshot(const std::string& markdown) noexcept;

    // Boot self-heal: inspects blackbox_fault.bin, quarantines culprit, returns last crash JSON.
    bool run_boot_self_heal(std::string* out_quarantined_fiber, std::string* out_crash_summary) noexcept;

    uint64_t create_checkpoint(const char* reason, bool is_crash_recovery = false) noexcept;
    int32_t rollback(uint64_t checkpoint_id, std::string* out_restored_page0) noexcept;
    int32_t list_checkpoints_json(char* out_json_buf, size_t buf_len) const noexcept;
    int32_t get_last_crash_report_json(char* out_json_buf, size_t buf_len) const noexcept;
    bool is_fiber_quarantined(const std::string& fiber_id) const noexcept;

private:
    std::string workspace_dir_;
    std::string fault_path_;
    std::string quarantine_path_;
    MemoryArenas* arenas_ = nullptr;
    mutable std::mutex mutex_;
    std::vector<CheckpointRecord> checkpoints_;
    std::vector<std::string> quarantined_fibers_;
    std::string last_crash_json_;
    std::string current_page0_;
    uint64_t next_checkpoint_id_ = 1;
};

} // namespace izanami
