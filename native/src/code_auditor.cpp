#include "code_auditor.hpp"

#include <algorithm>
#include <cstring>
#include <filesystem>
#include <fstream>

namespace izanami {

namespace {
int32_t copy_out_audit(const std::string& src, char* dst, size_t len) noexcept {
    if (!dst || len == 0) return IZANAMI_ERR_INVALID_ARG;
    const size_t n = std::min(src.size(), len - 1);
    if (n > 0) std::memcpy(dst, src.data(), n);
    dst[n] = '\0';
    return IZANAMI_OK;
}

bool contains_secret_prefix(const std::string& line) noexcept {
    return line.find("AIza") != std::string::npos ||
           line.find("sk-") != std::string::npos ||
           line.find("ghp_") != std::string::npos;
}
} // namespace

CodeAuditor::CodeAuditor(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

void CodeAuditor::set_workspace_dir(const std::string& dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    workspace_dir_ = dir;
}

std::string CodeAuditor::json_escape(const std::string& s) noexcept {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        if (c == '\\') out += "\\\\";
        else if (c == '"') out += "\\\"";
        else if (c == '\n') out += "\\n";
        else if (c == '\r') out += "\\r";
        else out.push_back(c);
    }
    return out;
}

void CodeAuditor::scan_file_agentshield(const std::string& file_path,
                                        const std::string& lang_hint,
                                        std::vector<AuditDiagnosticItem>& out_items) noexcept {
    std::ifstream ifs(file_path);
    if (!ifs.is_open()) return;

    const bool is_cpp = (lang_hint == "cpp" || lang_hint == "c++" ||
                         file_path.find(".cpp") != std::string::npos ||
                         file_path.find(".hpp") != std::string::npos);

    std::string line;
    int32_t lineno = 0;
    while (std::getline(ifs, line)) {
        ++lineno;
        if (line.find("{{VAULT:") != std::string::npos) {
            out_items.push_back({"semgrep", "ERROR", file_path, lineno, "izanami-no-vault-leak",
                                 "Unresolved {{VAULT:...}} secret token detected."});
        }
        if (contains_secret_prefix(line)) {
            out_items.push_back({"semgrep", "ERROR", file_path, lineno, "izanami-no-hardcoded-api-key",
                                 "Possible hardcoded API key prefix detected."});
        }
        if (line.find("rm -rf /") != std::string::npos || line.find("ptrace(") != std::string::npos) {
            out_items.push_back({"agentshield", "ERROR", file_path, lineno, "ecc-sandbox-isolation",
                                 "Forbidden destructive or ptrace call blocked by AgentShield."});
        }
        if (is_cpp) {
            if (line.find("dynamic_cast") != std::string::npos || line.find("typeid(") != std::string::npos) {
                out_items.push_back({"clang-tidy", "ERROR", file_path, lineno, "izanami-no-rtti",
                                     "RTTI usage violates -fno-rtti compiler contract."});
            }
            if (line.find("throw ") != std::string::npos || line.find("catch (") != std::string::npos ||
                line.find("catch(") != std::string::npos) {
                out_items.push_back({"clang-tidy", "ERROR", file_path, lineno, "izanami-no-exceptions",
                                     "C++ exception usage violates -fno-exceptions compiler contract."});
            }
        }
    }
}

int32_t CodeAuditor::run_audit(const char* target_path,
                               const char* language_hint,
                               char* out_unified_json,
                               size_t buf_len,
                               uint32_t* out_critical_count) noexcept {
    if (!target_path || !out_unified_json || buf_len == 0) return IZANAMI_ERR_INVALID_ARG;
    const std::string target(target_path);
    const std::string lang = language_hint ? language_hint : "auto";
    if (target.find("..") != std::string::npos) return IZANAMI_ERR_INVALID_ARG;

    std::vector<AuditDiagnosticItem> items;
    std::error_code ec;
    const std::filesystem::path p(target);
    if (std::filesystem::is_regular_file(p, ec)) {
        scan_file_agentshield(target, lang, items);
    } else if (std::filesystem::is_directory(p, ec)) {
        size_t scanned = 0;
        for (std::filesystem::recursive_directory_iterator it(p, std::filesystem::directory_options::skip_permission_denied, ec), end;
             it != end && !ec && scanned < 200; it.increment(ec)) {
            if (!it->is_regular_file(ec)) continue;
            const std::string ext = it->path().extension().string();
            if (ext == ".cpp" || ext == ".hpp" || ext == ".h" || ext == ".kt" || ext == ".py" || ext == ".sh") {
                scan_file_agentshield(it->path().string(), lang, items);
                ++scanned;
            }
        }
    }

    uint32_t critical = 0;
    std::string diags = "[";
    for (size_t i = 0; i < items.size(); ++i) {
        if (items[i].severity == "ERROR") ++critical;
        if (i > 0) diags += ",";
        diags += "{\"tool\":\"" + json_escape(items[i].tool) +
                 "\",\"severity\":\"" + json_escape(items[i].severity) +
                 "\",\"file\":\"" + json_escape(items[i].file) +
                 "\",\"line\":" + std::to_string(items[i].line) +
                 ",\"rule_id\":\"" + json_escape(items[i].rule_id) +
                 "\",\"message\":\"" + json_escape(items[i].message) + "\"}";
    }
    diags += "]";

    if (out_critical_count) *out_critical_count = critical;
    const std::string json = "{\"reporter\":\"reviewdog\",\"target\":\"" + json_escape(target) +
                             "\",\"critical_count\":" + std::to_string(critical) +
                             ",\"total_count\":" + std::to_string(items.size()) +
                             ",\"diagnostics\":" + diags + "}";
    scratchpad_.post("proot", fiber_id(),
                     ("Audit " + target + ": critical=" + std::to_string(critical)).c_str());
    return copy_out_audit(json, out_unified_json, buf_len);
}

} // namespace izanami
