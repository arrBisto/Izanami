#include "reverse_craft_bridge.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <cstring>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

namespace izanami {

namespace {
std::string escape_json_rc(const std::string& s) noexcept {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        if (c == '\\') out += "\\\\";
        else if (c == '"') out += "\\\"";
        else if (c == '\n') out += "\\n";
        else if (c == '\r') out += "\\r";
        else out.push_back(c);
    }
    return out;
}

bool is_safe_arg(const std::string& s) noexcept {
    if (s.empty() || s.size() > 512) return false;
    if (s.find("..") != std::string::npos || s.find("{{VAULT:") != std::string::npos) return false;
    if (s.find(';') != std::string::npos || s.find('|') != std::string::npos ||
        s.find('`') != std::string::npos || s.find("$(") != std::string::npos) return false;
    return true;
}

int32_t send_worker_ipc(const std::string& workspace_dir,
                        const std::string& req_json,
                        char* out_buf,
                        size_t buf_len) noexcept {
    const std::string sock_path = workspace_dir.empty()
        ? "/shared/ipc/izanami_worker.sock"
        : (workspace_dir + "/ipc/izanami_worker.sock");

    const int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) return IZANAMI_ERR_INTERNAL;

    struct sockaddr_un addr{};
    addr.sun_family = AF_UNIX;
    if (sock_path.size() >= sizeof(addr.sun_path)) {
        close(fd);
        return IZANAMI_ERR_INVALID_ARG;
    }
    std::memcpy(addr.sun_path, sock_path.c_str(), sock_path.size() + 1);

    if (connect(fd, reinterpret_cast<struct sockaddr*>(&addr), sizeof(addr)) != 0) {
        close(fd);
        return IZANAMI_ERR_NOT_INIT;
    }

    const ssize_t sent = send(fd, req_json.data(), req_json.size(), 0);
    if (sent <= 0) {
        close(fd);
        return IZANAMI_ERR_INTERNAL;
    }

    std::string resp;
    char chunk[1024];
    for (;;) {
        const ssize_t n = recv(fd, chunk, sizeof(chunk), 0);
        if (n <= 0) break;
        resp.append(chunk, static_cast<size_t>(n));
        if (resp.size() >= buf_len) break;
    }
    close(fd);
    const size_t copy_n = std::min(resp.size(), buf_len - 1);
    if (copy_n > 0) std::memcpy(out_buf, resp.data(), copy_n);
    out_buf[copy_n] = '\0';
    return copy_n > 0 ? IZANAMI_OK : IZANAMI_ERR_INTERNAL;
}
} // namespace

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
    const std::string target(target_path);
    const std::string m = mode ? mode : "static";
    if (!is_safe_arg(target) || !is_safe_arg(m)) return IZANAMI_ERR_INVALID_ARG;

    const std::string req = "{\"op\":\"exec\",\"argv\":[\"r2\",\"-q\",\"-c\",\"iI;iS\",\"-e\",\"scr.color=0\",\"" +
                            escape_json_rc(target) + "\"]}\n";
    const int32_t rc = send_worker_ipc(workspace_dir_, req, out_evidence_json, buf_len);
    if (rc == IZANAMI_OK) {
        scratchpad_.post("proot", "tools.reverse_craft", ("REA " + m + " completed for " + target).c_str());
        return IZANAMI_OK;
    }

    const std::string err = "{\"ok\":false,\"target\":\"" + escape_json_rc(target) +
                            "\",\"mode\":\"" + escape_json_rc(m) +
                            "\",\"error\":\"proot_worker_unavailable\"}";
    const size_t n = std::min(err.size(), buf_len - 1);
    std::memcpy(out_evidence_json, err.data(), n);
    out_evidence_json[n] = '\0';
    return IZANAMI_ERR_NOT_INIT;
}

int32_t ReverseCraftBridge::craft_start_rebuild(const char* target_uri_or_path,
                                                const char* spec_prompt,
                                                bool deep_mode,
                                                char* out_job_id,
                                                size_t id_len) noexcept {
    if (!target_uri_or_path || !out_job_id || id_len < 8) return IZANAMI_ERR_INVALID_ARG;
    const std::string target(target_uri_or_path);
    const std::string spec = spec_prompt ? spec_prompt : "";
    if (!is_safe_arg(target)) return IZANAMI_ERR_INVALID_ARG;

    const std::string job_id = "craft-" + std::to_string(next_job_id_++);
    const std::string req = "{\"op\":\"exec\",\"argv\":[\"craft-anything\",\"--mode\",\"" +
                            std::string(deep_mode ? "deep" : "clean-room") + "\",\"--job\",\"" +
                            job_id + "\",\"--target\",\"" + escape_json_rc(target) +
                            "\",\"--spec\",\"" + escape_json_rc(spec) + "\"]}\n";
    char ipc_out[512]{};
    const int32_t rc = send_worker_ipc(workspace_dir_, req, ipc_out, sizeof(ipc_out));
    scratchpad_.post("proot", "tools.reverse_craft",
                     (job_id + (rc == IZANAMI_OK ? " dispatched" : " worker_offline") + " target=" + target).c_str());

    const size_t n = std::min(job_id.size(), id_len - 1);
    std::memcpy(out_job_id, job_id.data(), n);
    out_job_id[n] = '\0';
    return rc;
}

} // namespace izanami
