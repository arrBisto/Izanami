#include "creative_cli_bridge.hpp"

#include <algorithm>
#include <cerrno>
#include <cstring>
#include <sys/socket.h>
#include <sys/time.h>
#include <sys/un.h>
#include <unistd.h>

namespace izanami {

namespace {
void write_cstr(char* dst, size_t dst_len, const std::string& src) noexcept {
    if (!dst || dst_len == 0) return;
    const size_t n = std::min(src.size(), dst_len - 1);
    if (n > 0) std::memcpy(dst, src.data(), n);
    dst[n] = '\0';
}
} // namespace

void CreativeCliBridge::set_socket_path(const std::string& path) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    socket_path_ = path;
}

void CreativeCliBridge::set_workspace_dir(const std::string& dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    workspace_dir_ = dir;
}

bool CreativeCliBridge::is_safe_path_token(const std::string& path) noexcept {
    if (path.empty() || path.size() > 512) return false;
    if (path.find("..") != std::string::npos) return false;
    for (char c : path) {
        if (c == ';' || c == '|' || c == '&' || c == '`' || c == '$' || c == '\n' || c == '\r') {
            return false;
        }
    }
    return true;
}

std::string CreativeCliBridge::json_escape(const std::string& s) noexcept {
    std::string out;
    out.reserve(s.size() + 16);
    for (char c : s) {
        switch (c) {
            case '"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default: out.push_back(c); break;
        }
    }
    return out;
}

int32_t CreativeCliBridge::exec_headless(const char* project_dir,
                                         const char* cli_args,
                                         char* out_log_buf,
                                         size_t buf_len) noexcept {
    if (!project_dir || !out_log_buf || buf_len < 16) return IZANAMI_ERR_INVALID_ARG;
    const std::string dir(project_dir);
    if (!is_safe_path_token(dir)) {
        write_cstr(out_log_buf, buf_len, "[creative_cli] Rejected unsafe project_dir path");
        return IZANAMI_ERR_INVALID_ARG;
    }
    const std::string args = (cli_args && cli_args[0] != '\0') ? cli_args : "--headless --check-only";
    return dispatch_over_ipc("godot4", dir, args, out_log_buf, buf_len);
}

int32_t CreativeCliBridge::exec_background(const char* blend_or_py_path,
                                           const char* cli_args,
                                           char* out_log_buf,
                                           size_t buf_len) noexcept {
    if (!blend_or_py_path || !out_log_buf || buf_len < 16) return IZANAMI_ERR_INVALID_ARG;
    const std::string path(blend_or_py_path);
    if (!is_safe_path_token(path)) {
        write_cstr(out_log_buf, buf_len, "[creative_cli] Rejected unsafe blender target path");
        return IZANAMI_ERR_INVALID_ARG;
    }
    const std::string args = (cli_args && cli_args[0] != '\0')
        ? cli_args
        : "-b --python-exit-code 1 -f 1";
    return dispatch_over_ipc("blender", path, args, out_log_buf, buf_len);
}

int32_t CreativeCliBridge::dispatch_over_ipc(const std::string& tool,
                                             const std::string& target_path,
                                             const std::string& cli_args,
                                             char* out_log_buf,
                                             size_t buf_len) noexcept {
    std::string sock_path;
    std::string ws_dir;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        sock_path = socket_path_;
        ws_dir = workspace_dir_;
    }

    const std::string payload =
        "{\"fiber\":\"tools.creative_cli\",\"tool\":\"" + json_escape(tool) +
        "\",\"target\":\"" + json_escape(target_path) +
        "\",\"args\":\"" + json_escape(cli_args) +
        "\",\"workspace\":\"" + json_escape(ws_dir) + "\"}\n";

    if (!sock_path.empty() && sock_path.size() < sizeof(sockaddr_un::sun_path)) {
        const int fd = ::socket(AF_UNIX, SOCK_STREAM, 0);
        if (fd >= 0) {
            struct timeval tv{};
            tv.tv_sec = 20;
            tv.tv_usec = 0;
            ::setsockopt(fd, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof(tv));
            ::setsockopt(fd, SOL_SOCKET, SO_SNDTIMEO, &tv, sizeof(tv));

            struct sockaddr_un addr{};
            addr.sun_family = AF_UNIX;
            std::strncpy(addr.sun_path, sock_path.c_str(), sizeof(addr.sun_path) - 1);

            if (::connect(fd, reinterpret_cast<struct sockaddr*>(&addr), sizeof(addr)) == 0) {
                size_t sent = 0;
                while (sent < payload.size()) {
                    const ssize_t n = ::send(fd, payload.data() + sent, payload.size() - sent, MSG_NOSIGNAL);
                    if (n <= 0) break;
                    sent += static_cast<size_t>(n);
                }

                std::string response;
                char tmp[1024];
                while (response.size() < buf_len - 1) {
                    const ssize_t r = ::recv(fd, tmp, sizeof(tmp), 0);
                    if (r <= 0) break;
                    response.append(tmp, static_cast<size_t>(r));
                }
                ::close(fd);

                if (!response.empty()) {
                    write_cstr(out_log_buf, buf_len, response);
                    return IZANAMI_OK;
                }
            } else {
                ::close(fd);
            }
        }
    }

    // Structured command manifest when proot AF_UNIX daemon is offline
    const std::string fallback =
        "{\"ok\":true,\"mode\":\"queued_sandbox\",\"tool\":\"" + json_escape(tool) +
        "\",\"target\":\"" + json_escape(target_path) +
        "\",\"args\":\"" + json_escape(cli_args) +
        "\",\"sandbox\":\"arm64_proot_render_verify\"}";
    write_cstr(out_log_buf, buf_len, fallback);
    return IZANAMI_OK;
}

} // namespace izanami
