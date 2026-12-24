#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct CppLibCatalogEntry {
    const char* id;
    const char* name;
    const char* category;
    const char* git_url;
    const char* default_tag;
    const char* default_cmake_flags;
    const char* description;
};

struct InstalledCppLibRecord {
    std::string id;
    std::string git_url;
    std::string git_tag;
    std::string cmake_flags;
    std::string install_prefix;
    bool target_android_arm64 = true;
    uint64_t installed_at_ms = 0;
};

class CppLibManager {
public:
    explicit CppLibManager(SwarmScratchPad& scratchpad) noexcept;
    ~CppLibManager() noexcept = default;

    CppLibManager(const CppLibManager&) = delete;
    CppLibManager& operator=(const CppLibManager&) = delete;

    void set_workspace_dir(const std::string& workspace_dir) noexcept;

    int32_t list_catalog_json(const char* search_query, char* out_json_buf, size_t buf_len) const noexcept;
    int32_t install_from_git(const char* lib_id,
                             const char* git_url,
                             const char* git_tag,
                             const char* cmake_flags,
                             bool target_android_arm64,
                             char* out_build_log,
                             size_t log_len) noexcept;
    int32_t list_installed_json(char* out_json_buf, size_t buf_len) const noexcept;
    int32_t remove(const char* lib_id) noexcept;

    static bool is_safe_lib_id(const char* s) noexcept;
    static bool is_safe_https_git_url(const char* s) noexcept;
    static bool is_safe_git_tag(const char* s) noexcept;
    static bool is_safe_cmake_flags(const char* s) noexcept;

private:
    std::string registry_path() const noexcept;
    std::string libs_root_dir() const noexcept;
    void load_registry_locked() noexcept;
    void save_registry_locked() const noexcept;

    SwarmScratchPad& scratchpad_;
    mutable std::mutex mutex_;
    std::string workspace_dir_;
    std::vector<InstalledCppLibRecord> installed_;
};

} // namespace izanami
