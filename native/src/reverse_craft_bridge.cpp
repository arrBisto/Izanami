#include "reverse_craft_bridge.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <cstring>

namespace izanami {

ReverseCraftBridge::ReverseCraftBridge(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

void ReverseCraftBridge::set_workspace_dir(const std::string& workspace_dir) noexcept {
    workspace_dir_ = workspace_dir;
}

int32_t ReverseCraftBridge::rea_inspect_target(const char* target_path,
                                               const char* mode,
                                               char* out_evidence_json,
                                               size_t buf_len) noexcept {
    if (!target_path || !out_evidence_json || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    const std::string m = mode ? mode : "static";
    const std::string json = std::string("{\"target\":\"") + target_path +
                             "\",\"mode\":\"" + m +
                             "\",\"sandbox\":\"isolated_proot\",\"status\":\"queued\"}";
    scratchpad_.post("proot", "tools.reverse_craft", json.c_str());
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_evidence_json, json.data(), n);
    out_evidence_json[n] = '\0';
    return IZANAMI_OK;
}

int32_t ReverseCraftBridge::craft_start_rebuild(const char* target_uri_or_path,
                                                const char* spec_prompt,
                                                bool deep_mode,
                                                char* out_job_id,
                                                size_t id_len) noexcept {
    if (!target_uri_or_path || !out_job_id || id_len < 8) return IZANAMI_ERR_INVALID_ARG;
    const std::string job_id = "craft-" + std::to_string(next_job_id_++);
    const std::string msg = job_id + " [" + (deep_mode ? "DEEP" : "CLEAN_ROOM") + "] target=" +
                            target_uri_or_path + " spec=" + (spec_prompt ? spec_prompt : "");
    scratchpad_.post("proot", "tools.reverse_craft", msg.c_str());
    const size_t n = std::min(job_id.size(), id_len - 1);
    std::memcpy(out_job_id, job_id.data(), n);
    out_job_id[n] = '\0';
    return IZANAMI_OK;
}

} // namespace izanami
