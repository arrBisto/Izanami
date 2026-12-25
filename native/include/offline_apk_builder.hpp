#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <string>

namespace izanami {

class OfflineApkBuilder {
public:
    explicit OfflineApkBuilder(SwarmScratchPad& scratchpad) noexcept;
    ~OfflineApkBuilder() noexcept = default;

    OfflineApkBuilder(const OfflineApkBuilder&) = delete;
    OfflineApkBuilder& operator=(const OfflineApkBuilder&) = delete;

    void set_workspace_dir(const std::string& workspace_dir) noexcept;
    int32_t compile_offline(const char* project_dir,
                            const char* project_type,
                            const char* out_apk_path,
                            char* out_build_log,
                            size_t log_len) noexcept;

private:
    SwarmScratchPad& scratchpad_;
    std::string workspace_dir_;
};

} // namespace izanami
