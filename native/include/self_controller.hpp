#pragma once
#include "izanami_c_abi.h"
#include "security_vault.hpp"
#include <cstddef>
#include <cstdint>
#include <string>

namespace izanami {

class SelfController {
public:
    explicit SelfController(SecurityVault& vault) noexcept;

    void set_navigate_callback(on_navigate_internal_fn cb) noexcept;
    int32_t open_tab(const char* route, const char* payload_json) const noexcept;
    int32_t vscode_open_file(const char* rel_path, int32_t line_number) const noexcept;
    int32_t github_trigger_and_poll_ci(const char* repo_slug,
                                       const char* workflow_file,
                                       char* out_status_json,
                                       size_t buf_len) const noexcept;
    static bool is_registered_relab_route(const char* route) noexcept;

private:
    SecurityVault& vault_;
    on_navigate_internal_fn on_navigate_ = nullptr;
};

} // namespace izanami
