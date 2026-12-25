#pragma once
#include "exclusive_scheduler.hpp"
#include "izanami_c_abi.h"
#include "soul_matrix.hpp"
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

struct llama_model;
struct llama_context;
struct llama_grammar;

namespace izanami {

class BrainLocal {
public:
    BrainLocal(ExclusiveScheduler& scheduler, SoulMatrix& soul) noexcept;
    ~BrainLocal() noexcept;

    BrainLocal(const BrainLocal&) = delete;
    BrainLocal& operator=(const BrainLocal&) = delete;

    void set_callbacks(const izanami_host_callbacks_t& callbacks) noexcept;
    int32_t load_model(const char* gguf_path, const char* mmproj_path, int32_t n_ctx) noexcept;
    void unload_model() noexcept;

    int32_t generate(const char* slot1_kernel,
                     const char* slot2_blueprint,
                     const char* slot3_swap_frame,
                     const char* user_prompt,
                     bool agent_ui_mode,
                     std::string* out_full_response) noexcept;

    void interrupt() noexcept;
    int32_t set_slot_budgets(const slot_budget_pod_t& budgets) noexcept;
    int32_t set_draft_model(const char* draft_gguf_path, int32_t n_draft_tokens) noexcept;
    int32_t save_kernel_kv_snapshot(const char* snapshot_path) noexcept;
    int32_t load_kernel_kv_snapshot(const char* snapshot_path) noexcept;
    bool is_model_loaded() const noexcept;
    float last_kv_reuse_pct() const noexcept;
    float last_tokens_per_sec() const noexcept;
    std::string active_model_path() const noexcept;

    static const char* ui_agent_bnf_grammar() noexcept;

private:
    static void ensure_backend_initialized() noexcept;
    void unload_model_locked() noexcept;
    std::string active_model_label_locked() const noexcept;
    bool is_gemma_model_locked() const noexcept;
    std::string format_prompt_with_template_locked(const std::string& system_prompt,
                                                   const std::string& user_prompt) const noexcept;
    size_t compute_unchanged_prefix_bytes(const std::string& next_prompt) const noexcept;

    ExclusiveScheduler& scheduler_;
    SoulMatrix& soul_;
    izanami_host_callbacks_t callbacks_{};
    mutable std::mutex mutex_;
    llama_model* model_ = nullptr;
    llama_context* ctx_ = nullptr;
    int32_t n_ctx_ = 4096;
    int32_t n_batch_ = 512;
    std::string model_path_;
    std::string mmproj_path_;
    std::string draft_model_path_;
    int32_t n_draft_tokens_ = 4;
    slot_budget_pod_t slot_budgets_{512, 768, 1024, 1792};
    std::string last_prompt_snapshot_;
    std::vector<int32_t> last_prompt_tokens_;
    std::atomic<bool> interrupted_{false};
    std::atomic<float> kv_reuse_pct_{0.0f};
    std::atomic<float> tokens_per_sec_{0.0f};
};

} // namespace izanami
