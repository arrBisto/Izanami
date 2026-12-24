#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>

namespace izanami {

class ICliAnythingBridge {
public:
    virtual ~ICliAnythingBridge() noexcept = default;
    virtual int32_t hub_search(const char* keyword, char* out_json_buf, size_t buf_len) noexcept = 0;
    virtual int32_t hub_install(const char* cli_name, char* out_log_buf, size_t buf_len) noexcept = 0;
    virtual int32_t generate_harness(const char* target_repo_or_api,
                                     const char* output_name,
                                     char* out_log_buf,
                                     size_t buf_len) noexcept = 0;
    virtual int32_t run_json(const char* cli_binary,
                             const char* args_json,
                             char* out_result_json,
                             size_t buf_len) noexcept = 0;
};

// Registered as tools.cli_anything inside Cordis-cpp.
// Connects over AF_UNIX to /opt/CLI-Anything and cli-hub inside the isolated proot sandbox.
class CliAnythingBridge final : public ICliAnythingBridge {
public:
    explicit CliAnythingBridge(SwarmScratchPad& scratchpad) noexcept;
    ~CliAnythingBridge() noexcept override = default;

    CliAnythingBridge(const CliAnythingBridge&) = delete;
    CliAnythingBridge& operator=(const CliAnythingBridge&) = delete;

    void set_socket_path(const std::string& path) noexcept;
    void set_workspace_dir(const std::string& dir) noexcept;

    int32_t hub_search(const char* keyword, char* out_json_buf, size_t buf_len) noexcept override;
    int32_t hub_install(const char* cli_name, char* out_log_buf, size_t buf_len) noexcept override;
    int32_t generate_harness(const char* target_repo_or_api,
                             const char* output_name,
                             char* out_log_buf,
                             size_t buf_len) noexcept override;
    int32_t run_json(const char* cli_binary,
                     const char* args_json,
                     char* out_result_json,
                     size_t buf_len) noexcept override;

    static bool is_safe_identifier(const std::string& token) noexcept;
    static constexpr const char* fiber_id() noexcept { return "tools.cli_anything"; }

private:
    int32_t send_ipc_request(const std::string& json_payload, char* out_buf, size_t buf_len) const noexcept;
    static bool passes_agentshield_check(const std::string& input) noexcept;
    static std::string json_escape(const std::string& s) noexcept;

    SwarmScratchPad& scratchpad_;
    mutable std::mutex mutex_;
    std::string socket_path_;
    std::string workspace_dir_;
};

} // namespace izanami
