#pragma once
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <string>

namespace izanami {

class VerifierIpcBridge {
public:
    void set_socket_path(const std::string& sock_path) noexcept;
    int32_t exec(verifier_opcode_t op,
                 target_cpu_arch_t arch,
                 const char* input_payload,
                 char* out_json_result,
                 size_t buf_len) const noexcept;

private:
    bool try_unix_socket(verifier_opcode_t op,
                         target_cpu_arch_t arch,
                         const char* input_payload,
                         std::string* out_json) const noexcept;

    std::string sock_path_;
};

} // namespace izanami
