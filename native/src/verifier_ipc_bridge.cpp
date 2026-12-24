#include "verifier_ipc_bridge.hpp"

#include <algorithm>
#include <cstring>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

namespace izanami {

void VerifierIpcBridge::set_socket_path(const std::string& sock_path) noexcept {
    sock_path_ = sock_path;
}

bool VerifierIpcBridge::try_unix_socket(verifier_opcode_t op,
                                        target_cpu_arch_t arch,
                                        const char* input_payload,
                                        std::string* out_json) const noexcept {
    if (sock_path_.empty() || !input_payload || !out_json) return false;
    const int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) return false;

    struct sockaddr_un addr{};
    addr.sun_family = AF_UNIX;
    std::strncpy(addr.sun_path, sock_path_.c_str(), sizeof(addr.sun_path) - 1);
    if (connect(fd, reinterpret_cast<struct sockaddr*>(&addr), sizeof(addr)) != 0) {
        close(fd);
        return false;
    }

    const uint32_t header[3] = {
        static_cast<uint32_t>(op),
        static_cast<uint32_t>(arch),
        static_cast<uint32_t>(std::strlen(input_payload))
    };
    send(fd, header, sizeof(header), 0);
    send(fd, input_payload, header[2], 0);

    char buf[4096];
    const ssize_t n = recv(fd, buf, sizeof(buf) - 1, 0);
    close(fd);
    if (n <= 0) return false;
    buf[n] = '\0';
    *out_json = buf;
    return true;
}

int32_t VerifierIpcBridge::exec(verifier_opcode_t op,
                                target_cpu_arch_t arch,
                                const char* input_payload,
                                char* out_json_result,
                                size_t buf_len) const noexcept {
    if (!input_payload || !out_json_result || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::string response;
    if (!try_unix_socket(op, arch, input_payload, &response)) {
        const char* arch_name = arch == ARCH_ARM64 ? "arm64" : (arch == ARCH_X86_64 ? "x86_64" : "arm32");
        response = std::string("{\"verified\":false,\"daemon_online\":false,\"arch\":\"") +
                   arch_name + "\",\"op\":" + std::to_string(static_cast<int>(op)) +
                   ",\"note\":\"Start izanami_verifierd inside proot sandbox for full SymEngine/Keystone/Capstone/Unicorn execution.\"}";
    }
    const size_t n = std::min(response.size(), buf_len - 1);
    std::memcpy(out_json_result, response.data(), n);
    out_json_result[n] = '\0';
    return IZANAMI_OK;
}

} // namespace izanami
