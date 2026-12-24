#pragma once
#include "blackbox_recorder.hpp"
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace izanami {

struct LoadedPlugin {
    std::string name;
    std::string so_path;
    void* dl_handle = nullptr;
    bool quarantined = false;
    launcher_tile_pod_t tile{};
    std::string tile_id;
    std::string tile_title;
    std::string tile_icon;
    std::string tile_route;
    std::string tile_parent;
};

class PluginForge {
public:
    explicit PluginForge(BlackBoxRecorder& blackbox) noexcept;
    ~PluginForge() noexcept;

    void set_workspace_dir(const std::string& workspace_dir) noexcept;
    void set_tiles_callback(on_tiles_updated_fn cb) noexcept;

    // ECC AgentShield static source code security scan
    static bool agent_shield_scan(const char* cpp_source, std::string* out_violation) noexcept;

    int32_t compile_and_load(const char* plugin_name,
                             const char* cpp_source_code,
                             char* out_compiler_log,
                             size_t log_len) noexcept;

    int32_t unload(const char* plugin_name) noexcept;
    int32_t list_fibers_json(char* out_json_buf, size_t buf_len) const noexcept;
    int32_t list_tiles_json(char* out_json_tiles, size_t buf_len) const noexcept;

private:
    BlackBoxRecorder& blackbox_;
    on_tiles_updated_fn on_tiles_updated_ = nullptr;
    mutable std::mutex mutex_;
    std::string plugins_dir_;
    std::unordered_map<std::string, LoadedPlugin> plugins_;
};

} // namespace izanami
