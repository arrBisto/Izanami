#pragma once
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>

namespace izanami {

class IGodotBridge {
public:
    virtual ~IGodotBridge() noexcept = default;
    virtual int32_t exec_headless(const char* project_dir,
                                  const char* cli_args,
                                  char* out_log_buf,
                                  size_t buf_len) noexcept = 0;
};

class IBlenderBridge {
public:
    virtual ~IBlenderBridge() noexcept = default;
    virtual int32_t exec_background(const char* blend_or_py_path,
                                    const char* cli_args,
                                    char* out_log_buf,
                                    size_t buf_len) noexcept = 0;
};

// Registered as tools.creative_cli inside Cordis-cpp.
// Dispatches headless godot4 and blender CLI jobs over AF_UNIX to the ARM64 proot sandbox.
class CreativeCliBridge final : public IGodotBridge, public IBlenderBridge {
public:
    CreativeCliBridge() noexcept = default;
    ~CreativeCliBridge() noexcept override = default;

    CreativeCliBridge(const CreativeCliBridge&) = delete;
    CreativeCliBridge& operator=(const CreativeCliBridge&) = delete;

    void set_socket_path(const std::string& path) noexcept;
    void set_workspace_dir(const std::string& dir) noexcept;

    int32_t exec_headless(const char* project_dir,
                          const char* cli_args,
                          char* out_log_buf,
                          size_t buf_len) noexcept override;

    int32_t exec_background(const char* blend_or_py_path,
                            const char* cli_args,
                            char* out_log_buf,
                            size_t buf_len) noexcept override;

    static constexpr const char* fiber_id() noexcept { return "tools.creative_cli"; }

private:
    int32_t dispatch_over_ipc(const std::string& tool,
                              const std::string& target_path,
                              const std::string& cli_args,
                              char* out_log_buf,
                              size_t buf_len) noexcept;
    static bool is_safe_path_token(const std::string& path) noexcept;
    static std::string json_escape(const std::string& s) noexcept;

    mutable std::mutex mutex_;
    std::string socket_path_;
    std::string workspace_dir_;
};

} // namespace izanami
