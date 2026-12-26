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

    // Advanced Theoretical Maths, Tensor Calculus/GR, PDE/Integral Transforms,
    // Quantum/Astrophysics & Step-by-Step Derivation Verifier with MPFR precision (64..4096 bits).
    static int32_t solve_advanced(advanced_math_mode_t mode,
                                  int32_t precision_bits,
                                  const char* expr_or_tensor_json,
                                  char* out_proof_markdown,
                                  size_t buf_len,
                                  bool* out_verified) noexcept;

private:
    static std::string solve_calculus(const std::string& expr, bool* out_verified) noexcept;
    static std::string solve_physics(const std::string& input, bool* out_verified) noexcept;
    static std::string solve_astrophysics(const std::string& input, bool* out_verified) noexcept;
    static std::string solve_engineering(const std::string& input, bool* out_verified) noexcept;

    static std::string solve_tensor_relativity(const std::string& input, int32_t prec_bits, bool* out_verified) noexcept;
    static std::string solve_pde_transforms(const std::string& input, int32_t prec_bits, bool* out_verified) noexcept;
    static std::string solve_quantum_astro(const std::string& input, int32_t prec_bits, bool* out_verified) noexcept;
    static std::string verify_theorem_steps(const std::string& input, int32_t prec_bits, bool* out_verified) noexcept;
};

} // namespace izanami
