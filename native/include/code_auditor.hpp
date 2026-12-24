#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct AuditDiagnosticItem {
    std::string tool;
    std::string severity; // "ERROR", "WARNING", "INFO"
    std::string file;
    int32_t line = 0;
    std::string rule_id;
    std::string message;
};

// Registered as system.code_auditor inside Cordis-cpp.
// Runs deterministic static rules (clang-tidy, cppcheck, Semgrep, detekt, reviewdog JSON output)
// plus built-in ECC AgentShield checks for zero exceptions/RTTI, secret hygiene, and sandbox safety.
class CodeAuditor {
public:
    explicit CodeAuditor(SwarmScratchPad& scratchpad) noexcept;
    ~CodeAuditor() noexcept = default;

    CodeAuditor(const CodeAuditor&) = delete;
    CodeAuditor& operator=(const CodeAuditor&) = delete;

    void set_workspace_dir(const std::string& dir) noexcept;

    int32_t run_audit(const char* target_path,
                      const char* language_hint,
                      char* out_unified_json,
                      size_t buf_len,
                      uint32_t* out_critical_count) noexcept;

    static constexpr const char* fiber_id() noexcept { return "system.code_auditor"; }

private:
    static void scan_file_agentshield(const std::string& file_path,
                                      const std::string& lang_hint,
                                      std::vector<AuditDiagnosticItem>& out_items) noexcept;
    static std::string json_escape(const std::string& s) noexcept;

    SwarmScratchPad& scratchpad_;
    mutable std::mutex mutex_;
    std::string workspace_dir_;
};

} // namespace izanami
