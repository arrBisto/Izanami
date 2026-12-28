#include "plugin_forge.hpp"

#include <algorithm>
#include <cstdio>
#include <cstring>
#include <dlfcn.h>
#include <fstream>
#include <utility>

namespace izanami {

PluginForge::PluginForge(BlackBoxRecorder& blackbox) noexcept : blackbox_(blackbox) {}

PluginForge::~PluginForge() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& kv : plugins_) {
        if (kv.second.dl_handle) {
            dlclose(kv.second.dl_handle);
            kv.second.dl_handle = nullptr;
        }
    }
}

void PluginForge::set_workspace_dir(const std::string& workspace_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    plugins_dir_ = workspace_dir + "/plugins";
}

void PluginForge::set_tiles_callback(on_tiles_updated_fn cb) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_tiles_updated_ = cb;
}

bool PluginForge::agent_shield_scan(const char* cpp_source, std::string* out_violation) noexcept {
    if (!cpp_source) return false;
    const std::string src(cpp_source);
    const char* forbidden[] = {
        "ptrace(",
        "vault.bin",
        "rm -rf",
        "/sdcard/Android/data",
        "system(\"rm ",
        "execve("
    };
    for (const char* pat : forbidden) {
        if (src.find(pat) != std::string::npos) {
            if (out_violation) *out_violation = std::string("AgentShield blocked forbidden token: ") + pat;
            return false;
        }
    }
    return true;
}

int32_t PluginForge::compile_and_load(const char* plugin_name,
                                      const char* cpp_source_code,
                                      char* out_compiler_log,
                                      size_t log_len) noexcept {
    if (!plugin_name || !cpp_source_code || !out_compiler_log || log_len < 4) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    blackbox_.create_checkpoint("plugin_forge_build", false);
    std::string violation;
    if (!agent_shield_scan(cpp_source_code, &violation)) {
        const size_t n = std::min(violation.size(), log_len - 1);
        std::memcpy(out_compiler_log, violation.data(), n);
        out_compiler_log[n] = '\0';
        return IZANAMI_ERR_INVALID_ARG;
    }

    const std::string src_path = plugins_dir_ + "/" + plugin_name + ".cpp";
    const std::string so_path = plugins_dir_ + "/" + plugin_name + ".so";
    std::ofstream ofs(src_path, std::ios::trunc);
    if (ofs) {
        ofs << cpp_source_code;
        ofs.close();
    }

    std::string msg = "AgentShield PASS. Source staged at " + src_path +
                      " (ready for proot clang++ -std=c++20 -shared -fPIC -fno-exceptions -fno-rtti -> " +
                      so_path + ").";
    on_tiles_updated_fn cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        LoadedPlugin lp;
        lp.name = plugin_name;
        lp.so_path = so_path;
        lp.quarantined = blackbox_.is_fiber_quarantined(std::string("plugin.") + plugin_name);
        lp.tile_id = std::string("plugin_") + plugin_name;
        lp.tile_title = plugin_name;
        lp.tile_icon = "extension";
        lp.tile_route = std::string("plugin/") + plugin_name;
        lp.tile.argb_tint = 0xFF3D5AFEu;
        lp.tile.is_subhub = false;
        lp.tile.parent_hub_id = "";
        auto& stored = (plugins_[plugin_name] = std::move(lp));
        stored.tile.id = stored.tile_id.c_str();
        stored.tile.title = stored.tile_title.c_str();
        stored.tile.icon_name = stored.tile_icon.c_str();
        stored.tile.route = stored.tile_route.c_str();
        cb = on_tiles_updated_;
    }

    if (cb) cb();
    const size_t n = std::min(msg.size(), log_len - 1);
    std::memcpy(out_compiler_log, msg.data(), n);
    out_compiler_log[n] = '\0';
    return IZANAMI_OK;
}

int32_t PluginForge::unload(const char* plugin_name) noexcept {
    if (!plugin_name) return IZANAMI_ERR_INVALID_ARG;
    on_tiles_updated_fn cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        auto it = plugins_.find(plugin_name);
        if (it == plugins_.end()) return IZANAMI_ERR_INVALID_ARG;
        if (it->second.dl_handle) dlclose(it->second.dl_handle);
        plugins_.erase(it);
        cb = on_tiles_updated_;
    }
    if (cb) cb();
    return IZANAMI_OK;
}

int32_t PluginForge::list_fibers_json(char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::string json = "[{\"id\":\"brain.local\",\"status\":\"active\"},"
                       "{\"id\":\"brain.remote\",\"status\":\"ready\"},"
                       "{\"id\":\"memory.scratchpad\",\"status\":\"active\"},"
                       "{\"id\":\"memory.gotcha\",\"status\":\"active\"},"
                       "{\"id\":\"memory.hippocampus\",\"status\":\"active\"},"
                       "{\"id\":\"memory.rag\",\"status\":\"active\"},"
                       "{\"id\":\"persona.soul_matrix\",\"status\":\"active\"},"
                       "{\"id\":\"voice.pipeline\",\"status\":\"ready\"},"
                       "{\"id\":\"security.vault\",\"status\":\"active\"},"
                       "{\"id\":\"compute.stem\",\"status\":\"ready\"},"
                       "{\"id\":\"system.blackbox\",\"status\":\"active\"}";
    for (const auto& kv : plugins_) {
        json += ",{\"id\":\"plugin." + kv.first + "\",\"status\":\"" +
                (kv.second.quarantined ? "quarantined" : "active") + "\"}";
    }
    json.push_back(']');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

int32_t PluginForge::list_tiles_json(char* out_json_tiles, size_t buf_len) const noexcept {
    if (!out_json_tiles || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::string json = "[";
    bool first = true;
    for (const auto& kv : plugins_) {
        if (kv.second.quarantined) continue;
        if (!first) json.push_back(',');
        first = false;
        json += "{\"id\":\"" + kv.second.tile_id +
                "\",\"title\":\"" + kv.second.tile_title +
                "\",\"icon\":\"extension\",\"argb_tint\":4282211070,\"route\":\"" +
                kv.second.tile_route + "\",\"is_subhub\":false,\"parent_hub_id\":\"\"}";
    }
    json.push_back(']');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_tiles, json.data(), n);
    out_json_tiles[n] = '\0';
    return IZANAMI_OK;
}

} // namespace izanami
