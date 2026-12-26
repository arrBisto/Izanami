#pragma once
#include "brain_local.hpp"
#include "code_auditor.hpp"
#include "exclusive_scheduler.hpp"
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include "verifier_ipc_bridge.hpp"

#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct PolygonFileNode {
    std::string rel_path;
    std::string abs_path;
    polygon_lang_t detected_lang = POLY_LANG_CPP20;
    uint64_t byte_size = 0;
    uint32_t loc = 0;
    std::vector<std::string> imports;
    std::vector<std::string> symbols;
    bool has_math_equations = false;
    bool is_binary_or_asm = false;
    uint32_t topo_order = 0;
};

struct PolygonConversionFileReport {
    std::string source_rel;
    std::string output_rel;
    uint32_t symbols_mapped = 0;
    bool math_optimized = false;
    bool zero_copy_applied = false;
    bool re_hook_used = false;
    uint32_t audit_criticals = 0;
    bool verified = false;
};

// Registered as engine.polygon inside Cordis-cpp.
// Performs 4-stage polyglot project transpilation:
//  1) Topological AST & dependency slicing via sparse file reads (no truncation)
//  2) Cross-subsystem fusion (Maths Lab equation detection & RE/ASM lifting hooks)
//  3) Idiomatic target synthesis with ExclusiveScheduler hot-swap to Qwen2.5-Coder-7B + 0.5B draft
//  4) Deterministic build/CodeAuditor verification & VSCodroid handoff report
class PolygonTranspiler {
public:
    PolygonTranspiler(ExclusiveScheduler& scheduler,
                      BrainLocal& brain_local,
                      CodeAuditor& auditor,
                      VerifierIpcBridge& verifier,
                      SwarmScratchPad& scratchpad) noexcept;
    ~PolygonTranspiler() noexcept = default;

    PolygonTranspiler(const PolygonTranspiler&) = delete;
    PolygonTranspiler& operator=(const PolygonTranspiler&) = delete;

    void set_workspace_and_models(const std::string& workspace_dir,
                                  const std::string& models_dir) noexcept;

    int32_t analyze_project(const char* source_path,
                            char* out_dep_graph_json,
                            size_t buf_len) noexcept;

    int32_t convert(const polygon_job_pod_t* job,
                    char* out_report_json,
                    size_t buf_len) noexcept;

    int32_t lift_asm_to_cpp20(target_cpu_arch_t arch,
                              const char* asm_or_hex,
                              char* out_cpp20_code,
                              size_t buf_len) noexcept;

    static const char* lang_name(polygon_lang_t lang) noexcept;
    static const char* lang_ext(polygon_lang_t lang) noexcept;
    static polygon_lang_t detect_lang_from_path(const std::string& path) noexcept;
    static constexpr const char* fiber_id() noexcept { return "engine.polygon"; }

private:
    bool resolve_safe_path(const char* input, std::string* out_abs) const noexcept;
    std::string find_model_file(const char* needle) const noexcept;
    static std::string json_escape(const std::string& s) noexcept;
    static std::vector<PolygonFileNode> scan_and_sort(const std::string& root_abs,
                                                      bool* out_has_cycle) noexcept;
    static std::string extract_idiomatic_conversion(const PolygonFileNode& node,
                                                    const std::string& src_text,
                                                    const polygon_job_pod_t& job,
                                                    PolygonConversionFileReport* out_rep) noexcept;
    static std::string synthesize_cpp_from_asm_lines(target_cpu_arch_t arch,
                                                     const std::string& asm_text) noexcept;
    static bool run_sandbox_build_check(polygon_lang_t target_lang,
                                        const std::string& out_dir,
                                        std::string* out_log) noexcept;

    ExclusiveScheduler& scheduler_;
    BrainLocal& brain_local_;
    CodeAuditor& auditor_;
    VerifierIpcBridge& verifier_;
    SwarmScratchPad& scratchpad_;
    mutable std::mutex mutex_;
    std::string workspace_dir_;
    std::string models_dir_;
};

} // namespace izanami
