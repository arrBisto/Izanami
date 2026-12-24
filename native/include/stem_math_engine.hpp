#pragma once
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <string>

namespace izanami {

class StemMathEngine {
public:
    static int32_t solve(stem_domain_t domain,
                         const char* expression_or_json,
                         char* out_verified_result,
                         size_t buf_len,
                         bool* out_is_verified) noexcept;

private:
    static std::string solve_calculus(const std::string& expr, bool* out_verified) noexcept;
    static std::string solve_physics(const std::string& input, bool* out_verified) noexcept;
    static std::string solve_astrophysics(const std::string& input, bool* out_verified) noexcept;
    static std::string solve_engineering(const std::string& input, bool* out_verified) noexcept;
};

} // namespace izanami
