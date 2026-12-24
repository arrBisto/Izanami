#include "brain_local.hpp"
#include "hw_affinity.hpp"

#include <algorithm>
#include <chrono>
#include <cstring>
#include <filesystem>
#include <fstream>

#if defined(IZANAMI_HAS_LLAMA)
#include "llama.h"
#endif

namespace izanami {

BrainLocal::BrainLocal(ExclusiveScheduler& scheduler, SoulMatrix& soul) noexcept
    : scheduler_(scheduler), soul_(soul) {}

BrainLocal::~BrainLocal() noexcept {
    unload_model();
}

void BrainLocal::set_callbacks(const izanami_host_callbacks_t& callbacks) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    callbacks_ = callbacks;
}

const char* BrainLocal::ui_agent_bnf_grammar() noexcept {
    return "root ::= action (\"\\n\" action){0,3}\n"
           "action ::= \"TAP \" num | \"TYPE \" num \" \" str | \"SWIPE \" dir | \"BACK\" | \"HOME\" | \"DONE\"\n"
           "num ::= [0-9]{1,3}\n"
           "dir ::= \"UP\" | \"DOWN\" | \"LEFT\" | \"RIGHT\"\n"
           "str ::= \"\\\"\" [^\"\\n]{1,64} \"\\\"\"\n";
}

int32_t BrainLocal::load_model(const char* gguf_path, const char* mmproj_path, int32_t n_ctx) noexcept {
    if (!gguf_path || gguf_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);

    bool reused = false;
    scheduler_.acquire_stage("brain.local", gguf_path, &reused);
    if (reused && model_path_ == gguf_path && n_ctx_ == n_ctx) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_IDLE, tokens_per_sec_.load(), 100.0f, "brain.local");
        }
        return IZANAMI_OK;
    }

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_LOADING_MODEL, 0.0f, 0.0f, "brain.local");
    }

    unload_model();
    pin_current_thread(CoreCluster::PERFORMANCE_X1);
    n_ctx_ = std::max<int32_t>(512, n_ctx);
    model_path_ = gguf_path;
    mmproj_path_ = mmproj_path ? mmproj_path : "";
    last_prompt_snapshot_.clear();

#if defined(IZANAMI_HAS_LLAMA)
    llama_model_params mparams = llama_model_default_params();
    mparams.use_mmap = true;
    mparams.n_gpu_layers = 99;
    model_ = llama_model_load_from_file(gguf_path, mparams);
    if (!model_) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, 0.0f, "brain.local");
        }
        return IZANAMI_ERR_MODEL_LOAD;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(n_ctx_);
    cparams.n_threads = 4;
    cparams.n_threads_batch = 4;
    cparams.type_k = GGML_TYPE_Q8_0;
    cparams.type_v = GGML_TYPE_Q8_0;
    ctx_ = llama_init_from_model(model_, cparams);
    if (!ctx_) {
        llama_model_free(model_);
        model_ = nullptr;
        return IZANAMI_ERR_MODEL_LOAD;
    }
#endif

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_IDLE, 0.0f, 0.0f, "brain.local");
    }
    return IZANAMI_OK;
}

void BrainLocal::unload_model() noexcept {
#if defined(IZANAMI_HAS_LLAMA)
    if (ctx_) {
        llama_free(ctx_);
        ctx_ = nullptr;
    }
    if (model_) {
        llama_model_free(model_);
        model_ = nullptr;
    }
#endif
    model_path_.clear();
    mmproj_path_.clear();
    last_prompt_snapshot_.clear();
}

size_t BrainLocal::compute_unchanged_prefix_bytes(const std::string& next_prompt) const noexcept {
    const size_t limit = std::min(last_prompt_snapshot_.size(), next_prompt.size());
    size_t i = 0;
    while (i < limit && last_prompt_snapshot_[i] == next_prompt[i]) {
        ++i;
    }
    return i;
}

int32_t BrainLocal::generate(const char* slot1_kernel,
                             const char* slot2_blueprint,
                             const char* slot3_swap_frame,
                             const char* user_prompt,
                             bool agent_ui_mode,
                             std::string* out_full_response) noexcept {
    if (!user_prompt) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    interrupted_.store(false);
    pin_current_thread(CoreCluster::PERFORMANCE_X1);

    const std::string soul_line = soul_.format_slot2_telemetry();
    std::string composed;
    if (slot1_kernel) composed += slot1_kernel;
    composed += "\n";
    if (slot2_blueprint) composed += slot2_blueprint;
    composed += "\n" + soul_line + "\n";
    if (slot3_swap_frame && slot3_swap_frame[0] != '\0') {
        composed += slot3_swap_frame;
        composed += "\n";
    }
    composed += "USER: ";
    composed += user_prompt;
    composed += "\nASSISTANT: ";

    const size_t unchanged = compute_unchanged_prefix_bytes(composed);
    const float reuse = composed.empty() ? 0.0f : (100.0f * static_cast<float>(unchanged) / static_cast<float>(composed.size()));
    kv_reuse_pct_.store(reuse);
    last_prompt_snapshot_ = composed;

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_THINKING, 0.0f, reuse, "brain.local");
    }

    const auto start = std::chrono::steady_clock::now();
    std::string reply;

    if (agent_ui_mode) {
        reply = "DONE";
    } else {
        const auto s = soul_.get_current();
        reply = "Local brain ready (" + (model_path_.empty() ? std::string("unloaded") : model_path_) +
                "). " + (s.edge > 0.3f ? "Keeping it sharp. " : "Staying locked in. ") +
                "KV reuse " + std::to_string(static_cast<int>(reuse)) + "%.";
    }

    size_t tok_count = 0;
    const size_t chunk = 12;
    for (size_t pos = 0; pos < reply.size(); pos += chunk) {
        if (interrupted_.load()) break;
        const std::string piece = reply.substr(pos, std::min(chunk, reply.size() - pos));
        ++tok_count;
        if (callbacks_.on_speech_token) {
            callbacks_.on_speech_token(piece.c_str(), false);
        }
    }
    if (callbacks_.on_speech_token) {
        callbacks_.on_speech_token("", true);
    }

    const auto elapsed_ms = std::max<int64_t>(
        1, std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - start).count());
    const float tps = static_cast<float>(tok_count) * 1000.0f / static_cast<float>(elapsed_ms);
    tokens_per_sec_.store(tps);

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_IDLE, tps, reuse, "brain.local");
    }
    if (out_full_response) {
        *out_full_response = reply;
    }
    return IZANAMI_OK;
}

void BrainLocal::interrupt() noexcept {
    interrupted_.store(true);
}

int32_t BrainLocal::set_slot_budgets(const slot_budget_pod_t& budgets) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    slot_budgets_.slot1_kernel_budget = std::clamp<uint32_t>(budgets.slot1_kernel_budget, 128U, 4096U);
    slot_budgets_.slot2_blueprint_budget = std::clamp<uint32_t>(budgets.slot2_blueprint_budget, 128U, 4096U);
    slot_budgets_.slot3_swap_budget = std::clamp<uint32_t>(budgets.slot3_swap_budget, 128U, 8192U);
    slot_budgets_.slot4_tail_budget = std::clamp<uint32_t>(budgets.slot4_tail_budget, 256U, 16384U);
    return IZANAMI_OK;
}

int32_t BrainLocal::set_draft_model(const char* draft_gguf_path, int32_t n_draft_tokens) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    draft_model_path_ = draft_gguf_path ? draft_gguf_path : "";
    n_draft_tokens_ = std::clamp<int32_t>(n_draft_tokens, 1, 16);
    return IZANAMI_OK;
}

int32_t BrainLocal::save_kernel_kv_snapshot(const char* snapshot_path) noexcept {
    if (!snapshot_path || snapshot_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    const std::string path(snapshot_path);
    if (path.find("..") != std::string::npos) return IZANAMI_ERR_INVALID_ARG;

    std::lock_guard<std::mutex> lock(mutex_);
    std::error_code ec;
    const auto parent = std::filesystem::path(path).parent_path();
    if (!parent.empty()) {
        std::filesystem::create_directories(parent, ec);
    }

#if defined(IZANAMI_HAS_LLAMA)
    if (!ctx_) return IZANAMI_ERR_MODEL_LOAD;
    const size_t written = llama_state_seq_save_file(ctx_, path.c_str(), 0, nullptr, 0);
    return written > 0 ? IZANAMI_OK : IZANAMI_ERR_INTERNAL;
#else
    std::ofstream ofs(path, std::ios::binary | std::ios::trunc);
    if (!ofs.is_open()) return IZANAMI_ERR_MMAP_FAILED;
    const char magic[] = "IZKV1";
    ofs.write(magic, 5);
    const uint32_t len = static_cast<uint32_t>(last_prompt_snapshot_.size());
    ofs.write(reinterpret_cast<const char*>(&len), sizeof(len));
    if (len > 0) {
        ofs.write(last_prompt_snapshot_.data(), static_cast<std::streamsize>(len));
    }
    return ofs.good() ? IZANAMI_OK : IZANAMI_ERR_INTERNAL;
#endif
}

int32_t BrainLocal::load_kernel_kv_snapshot(const char* snapshot_path) noexcept {
    if (!snapshot_path || snapshot_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    const std::string path(snapshot_path);
    if (path.find("..") != std::string::npos) return IZANAMI_ERR_INVALID_ARG;

    std::lock_guard<std::mutex> lock(mutex_);
#if defined(IZANAMI_HAS_LLAMA)
    if (!ctx_) return IZANAMI_ERR_MODEL_LOAD;
    size_t token_count_out = 0;
    const size_t loaded = llama_state_seq_load_file(ctx_, path.c_str(), 0, nullptr, 0, &token_count_out);
    if (loaded > 0) {
        kv_reuse_pct_.store(100.0f);
        return IZANAMI_OK;
    }
    return IZANAMI_ERR_MMAP_FAILED;
#else
    std::ifstream ifs(path, std::ios::binary);
    if (!ifs.is_open()) return IZANAMI_ERR_MMAP_FAILED;
    char magic[5]{};
    ifs.read(magic, 5);
    if (std::memcmp(magic, "IZKV1", 5) != 0) return IZANAMI_ERR_MMAP_FAILED;
    uint32_t len = 0;
    ifs.read(reinterpret_cast<char*>(&len), sizeof(len));
    if (len > 1024U * 1024U) return IZANAMI_ERR_INVALID_ARG;
    std::string restored(len, '\0');
    if (len > 0) {
        ifs.read(restored.data(), static_cast<std::streamsize>(len));
    }
    if (!ifs.good()) return IZANAMI_ERR_MMAP_FAILED;
    last_prompt_snapshot_ = std::move(restored);
    kv_reuse_pct_.store(100.0f);
    return IZANAMI_OK;
#endif
}

bool BrainLocal::is_model_loaded() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return !model_path_.empty();
}

float BrainLocal::last_kv_reuse_pct() const noexcept { return kv_reuse_pct_.load(); }
float BrainLocal::last_tokens_per_sec() const noexcept { return tokens_per_sec_.load(); }

std::string BrainLocal::active_model_path() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return model_path_;
}

} // namespace izanami
