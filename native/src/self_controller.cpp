#include "self_controller.hpp"

#include <algorithm>
#include <cstring>

namespace izanami {

namespace {
constexpr const char* kReLabSubRoutes[] = {
    "relab/apk",
    "relab/evidence_hex",
    "relab/disasm",
    "relab/craft",
    "relab/audit",
    "relab/ripper",
    "relab/cli_gen",
    "relab/github_ci"
};
} // namespace

SelfController::SelfController(SecurityVault& vault) noexcept : vault_(vault) {}

void SelfController::set_navigate_callback(on_navigate_internal_fn cb) noexcept {
    on_navigate_ = cb;
}

bool SelfController::is_registered_relab_route(const char* route) noexcept {
    if (!route) return false;
    for (const char* r : kReLabSubRoutes) {
        if (std::strcmp(route, r) == 0) return true;
    }
    return false;
}

int32_t SelfController::open_tab(const char* route, const char* payload_json) const noexcept {
    if (!route || route[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    if (std::strncmp(route, "relab/", 6) == 0 && !is_registered_relab_route(route)) {
        return IZANAMI_ERR_INVALID_ARG;
    }
    if (on_navigate_) {
        on_navigate_(route, payload_json ? payload_json : "{}");
    }
    return IZANAMI_OK;
}

int32_t SelfController::vscode_open_file(const char* rel_path, int32_t line_number) const noexcept {
    if (!rel_path) return IZANAMI_ERR_INVALID_ARG;
    const std::string payload = std::string("{\"file\":\"") + rel_path +
                                "\",\"line\":" + std::to_string(line_number) + "}";
    if (on_navigate_) on_navigate_("vscodroid", payload.c_str());
    return IZANAMI_OK;
}

int32_t SelfController::github_trigger_and_poll_ci(const char* repo_slug,
                                                   const char* workflow_file,
                                                   char* out_status_json,
                                                   size_t buf_len) const noexcept {
    if (!repo_slug || !workflow_file || !out_status_json || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    const bool has_vault = vault_.is_unlocked();
    const std::string json = std::string("{\"repo\":\"") + repo_slug +
                             "\",\"workflow\":\"" + workflow_file +
                             "\",\"vault_ready\":" + (has_vault ? "true" : "false") +
                             ",\"status\":\"dispatched\"}";
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_status_json, json.data(), n);
    out_status_json[n] = '\0';
    return IZANAMI_OK;
}

} // namespace izanami
