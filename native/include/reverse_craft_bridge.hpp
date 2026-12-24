#pragma once
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <string>

namespace izanami {

class ReverseCraftBridge {
public:
    explicit ReverseCraftBridge(SwarmScratchPad& scratchpad) noexcept;
    void set_workspace_dir(const std::string& workspace_dir) noexcept;

    int32_t rea_inspect_target(const char* target_path,
                               const char* mode,
                               char* out_evidence_json,
                               size_t buf_len) noexcept;

    int32_t craft_start_rebuild(const char* target_uri_or_path,
                                const char* spec_prompt,
                                bool deep_mode,
                                char* out_job_id,
                                size_t id_len) noexcept;

private:
    SwarmScratchPad& scratchpad_;
    std::string workspace_dir_;
    uint64_t next_job_id_ = 1;
};

} // namespace izanami
