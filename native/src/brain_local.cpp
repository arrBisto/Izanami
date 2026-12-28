#include "brain_local.hpp"
#include "hw_affinity.hpp"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <thread>
#include <utility>
#include <vector>

#if defined(IZANAMI_HAS_LLAMA)
#include "ggml-backend.h"
#include "llama.h"
#endif

namespace izanami {

namespace {
constexpr int32_t kDefaultContextSize = 4096;
constexpr int32_t kDefaultBatchSize = 512;
constexpr int32_t kMaxGeneratedTokens = 1024;
constexpr float kSamplerTemp = 0.8f;
constexpr float kSamplerTopP = 0.92f;
constexpr int32_t kSamplerTopK = 40;
constexpr float kSamplerMinP = 0.05f;

std::string to_lower_str(const std::string& input) noexcept {
    std::string out = input;
    for (char& ch : out) {
        ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
    }
    return out;
}

std::string basename_of(const std::string& path) noexcept {
    const size_t slash = path.find_last_of("/\\");
    if (slash == std::string::npos) return path;
    return path.substr(slash + 1);
}
} // namespace

BrainLocal::BrainLocal(ExclusiveScheduler& scheduler, SoulMatrix& soul) noexcept
    : scheduler_(scheduler), soul_(soul) {}

BrainLocal::~BrainLocal() noexcept {
    unload_model();
}

void BrainLocal::ensure_backend_initialized() noexcept {
#if defined(IZANAMI_HAS_LLAMA)
    // Lock-free one-time init (safe under -fno-exceptions).
    static std::atomic<int> backend_state{0}; // 0=uninit, 1=initing, 2=ready
    int expected = 0;
    if (backend_state.compare_exchange_strong(expected, 1, std::memory_order_acq_rel)) {
        ggml_backend_load_all();
        llama_backend_init();
        backend_state.store(2, std::memory_order_release);
    } else {
        while (backend_state.load(std::memory_order_acquire) != 2) {
            std::this_thread::yield();
        }
    }
#endif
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

std::string BrainLocal::active_model_label_locked() const noexcept {
    if (model_path_.empty()) return "brain.local";
    return basename_of(model_path_);
}

bool BrainLocal::is_gemma_model_locked() const noexcept {
    return to_lower_str(model_path_).find("gemma") != std::string::npos;
}

void BrainLocal::unload_model_locked() noexcept {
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
    last_prompt_tokens_.clear();
}

int32_t BrainLocal::load_model(const char* gguf_path, const char* mmproj_path, int32_t n_ctx) noexcept {
    if (!gguf_path || gguf_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);

    const int32_t effective_n_ctx = (n_ctx > 0) ? n_ctx : kDefaultContextSize;
    const std::string requested_label = basename_of(std::string(gguf_path));

    pin_current_thread(CoreCluster::PERFORMANCE_X1);

    bool reused = false;
    scheduler_.acquire_stage("brain.local", gguf_path, &reused);
    if (reused && model_ != nullptr && ctx_ != nullptr &&
        model_path_ == gguf_path && n_ctx_ == effective_n_ctx) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_IDLE, tokens_per_sec_.load(), 100.0f, requested_label.c_str());
        }
        return IZANAMI_OK;
    }

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_LOADING_MODEL, 0.0f, 0.0f, requested_label.c_str());
    }

    unload_model_locked();
    n_ctx_ = effective_n_ctx;
    n_batch_ = kDefaultBatchSize;

#if defined(IZANAMI_HAS_LLAMA)
    ensure_backend_initialized();

    llama_model_params mparams = llama_model_default_params();
    mparams.load_mode = LLAMA_LOAD_MODE_MMAP;
    mparams.n_gpu_layers = 99;
    model_ = llama_model_load_from_file(gguf_path, mparams);
    if (!model_) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, 0.0f, requested_label.c_str());
        }
        return IZANAMI_ERR_MODEL_LOAD;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(n_ctx_);
    cparams.n_batch = static_cast<uint32_t>(n_batch_);
    cparams.n_ubatch = static_cast<uint32_t>(n_batch_);
    cparams.n_threads = 4;
    cparams.n_threads_batch = 4;
    cparams.type_k = GGML_TYPE_Q8_0;
    cparams.type_v = GGML_TYPE_Q8_0;

    ctx_ = llama_init_from_model(model_, cparams);
    if (!ctx_) {
        llama_model_free(model_);
        model_ = nullptr;
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, 0.0f, requested_label.c_str());
        }
        return IZANAMI_ERR_MODEL_LOAD;
    }

    model_path_ = gguf_path;
    mmproj_path_ = mmproj_path ? mmproj_path : "";
    last_prompt_snapshot_.clear();
    last_prompt_tokens_.clear();

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_IDLE, 0.0f, 0.0f, requested_label.c_str());
    }
    return IZANAMI_OK;
#else
    (void)mmproj_path;
    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, 0.0f, requested_label.c_str());
    }
    return IZANAMI_ERR_MODEL_LOAD;
#endif
}

void BrainLocal::unload_model() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    unload_model_locked();
}

size_t BrainLocal::compute_unchanged_prefix_bytes(const std::string& next_prompt) const noexcept {
    const size_t limit = std::min(last_prompt_snapshot_.size(), next_prompt.size());
    size_t i = 0;
    while (i < limit && last_prompt_snapshot_[i] == next_prompt[i]) {
        ++i;
    }
    return i;
}

std::string BrainLocal::format_prompt_with_template_locked(const std::string& system_prompt,
                                                           const std::string& user_prompt) const noexcept {
#if defined(IZANAMI_HAS_LLAMA)
    if (model_) {
        const char* tmpl = llama_model_chat_template(model_, nullptr);
        if (tmpl && tmpl[0] != '\0') {
            llama_chat_message msgs[2]{};
            msgs[0].role = "system";
            msgs[0].content = system_prompt.c_str();
            msgs[1].role = "user";
            msgs[1].content = user_prompt.c_str();

            const int32_t needed = llama_chat_apply_template(tmpl, msgs, 2, true, nullptr, 0);
            if (needed > 0) {
                std::string formatted(static_cast<size_t>(needed) + 1, '\0');
                const int32_t written = llama_chat_apply_template(
                    tmpl, msgs, 2, true, formatted.data(), static_cast<int32_t>(formatted.size()));
                if (written > 0) {
                    formatted.resize(static_cast<size_t>(written));
                    return formatted;
                }
            }
        }
    }
#endif
    if (is_gemma_model_locked()) {
        return "<start_of_turn>user\n" + system_prompt + "\n\n" + user_prompt +
               "<end_of_turn>\n<start_of_turn>model\n";
    }
    return "<|im_start|>system\n" + system_prompt + "<|im_end|>\n<|im_start|>user\n" +
           user_prompt + "<|im_end|>\n<|im_start|>assistant\n";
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

    const std::string model_label = active_model_label_locked();

#if defined(IZANAMI_HAS_LLAMA)
    if (!model_ || !ctx_) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, 0.0f, model_label.c_str());
        }
        if (callbacks_.on_speech_token) {
            callbacks_.on_speech_token("", true);
        }
        return IZANAMI_ERR_MODEL_LOAD;
    }

    const std::string soul_directive = soul_.format_slot2_telemetry();
    std::string system_prompt = soul_directive;
    if (slot1_kernel && slot1_kernel[0] != '\0') {
        system_prompt += "\n";
        system_prompt += slot1_kernel;
    }
    if (slot2_blueprint && slot2_blueprint[0] != '\0') {
        system_prompt += "\n";
        system_prompt += slot2_blueprint;
    }
    if (slot3_swap_frame && slot3_swap_frame[0] != '\0') {
        system_prompt += "\n";
        system_prompt += slot3_swap_frame;
    }
    if (agent_ui_mode) {
        system_prompt += "\nRespond strictly with valid UI agent actions matching the grammar.";
    }

    const std::string formatted_prompt = format_prompt_with_template_locked(system_prompt, user_prompt);
    const size_t unchanged = compute_unchanged_prefix_bytes(formatted_prompt);
    const float reuse = formatted_prompt.empty()
                            ? 0.0f
                            : (100.0f * static_cast<float>(unchanged) / static_cast<float>(formatted_prompt.size()));
    kv_reuse_pct_.store(reuse);
    last_prompt_snapshot_ = formatted_prompt;

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_THINKING, 0.0f, reuse, model_label.c_str());
    }

    const llama_vocab* vocab = llama_model_get_vocab(model_);
    if (!vocab) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, reuse, model_label.c_str());
        }
        if (callbacks_.on_speech_token) {
            callbacks_.on_speech_token("", true);
        }
        return IZANAMI_ERR_INTERNAL;
    }

    // Two-pass tokenization with exact buffer sizing.
    const int32_t prompt_len = static_cast<int32_t>(formatted_prompt.size());
    const int32_t token_est = -llama_tokenize(vocab, formatted_prompt.c_str(), prompt_len, nullptr, 0, true, true);
    if (token_est <= 0) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, reuse, model_label.c_str());
        }
        if (callbacks_.on_speech_token) {
            callbacks_.on_speech_token("", true);
        }
        return IZANAMI_ERR_INTERNAL;
    }

    std::vector<llama_token> prompt_tokens(static_cast<size_t>(token_est));
    const int32_t n_prompt = llama_tokenize(
        vocab, formatted_prompt.c_str(), prompt_len,
        prompt_tokens.data(), static_cast<int32_t>(prompt_tokens.size()),
        true, true);
    if (n_prompt <= 0) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, reuse, model_label.c_str());
        }
        if (callbacks_.on_speech_token) {
            callbacks_.on_speech_token("", true);
        }
        return IZANAMI_ERR_INTERNAL;
    }
    prompt_tokens.resize(static_cast<size_t>(n_prompt));

    // Guard context window so we always retain space for output tokens.
    const int32_t max_prompt_tokens = std::max<int32_t>(64, n_ctx_ - 64);
    if (static_cast<int32_t>(prompt_tokens.size()) > max_prompt_tokens) {
        const size_t drop = prompt_tokens.size() - static_cast<size_t>(max_prompt_tokens);
        prompt_tokens.erase(prompt_tokens.begin(), prompt_tokens.begin() + static_cast<std::ptrdiff_t>(drop));
    }

    // Compute exact common token prefix for true KV-cache prefix reuse (SLOT_1 + SLOT_2 locked).
    const int32_t total_prompt = static_cast<int32_t>(prompt_tokens.size());
    size_t common_prefix_tokens = 0;
    const size_t cmp_limit = std::min(last_prompt_tokens_.size(), prompt_tokens.size());
    while (common_prefix_tokens < cmp_limit &&
           last_prompt_tokens_[common_prefix_tokens] == static_cast<int32_t>(prompt_tokens[common_prefix_tokens])) {
        ++common_prefix_tokens;
    }
    // Always evaluate at least 1 suffix token so fresh logits are available for sampling.
    if (common_prefix_tokens >= prompt_tokens.size() && common_prefix_tokens > 0) {
        --common_prefix_tokens;
    }

    const float token_reuse = (total_prompt > 0)
        ? (100.0f * static_cast<float>(common_prefix_tokens) / static_cast<float>(total_prompt))
        : reuse;
    kv_reuse_pct_.store(token_reuse);

    llama_memory_t mem = llama_get_memory(ctx_);
    if (common_prefix_tokens > 0) {
        // Evict only the modified suffix from seq 0, keeping SLOT_1_KERNEL & SLOT_2_BLUEPRINT cached.
        llama_memory_seq_rm(mem, 0, static_cast<llama_pos>(common_prefix_tokens), -1);
    } else {
        llama_memory_clear(mem, true);
    }

    const auto start = std::chrono::steady_clock::now();
    int32_t n_decoded_prompt = static_cast<int32_t>(common_prefix_tokens);
    while (n_decoded_prompt < total_prompt) {
        if (interrupted_.load()) {
            if (callbacks_.on_speech_token) {
                callbacks_.on_speech_token("", true);
            }
            if (callbacks_.on_state_changed) {
                callbacks_.on_state_changed(AGENT_STATE_IDLE, tokens_per_sec_.load(), token_reuse, model_label.c_str());
            }
            return IZANAMI_OK;
        }
        const int32_t chunk_len = std::min<int32_t>(n_batch_, total_prompt - n_decoded_prompt);
        llama_batch batch = llama_batch_get_one(prompt_tokens.data() + n_decoded_prompt, chunk_len);
        if (llama_decode(ctx_, batch) != 0) {
            last_prompt_tokens_.clear();
            if (callbacks_.on_state_changed) {
                callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, token_reuse, model_label.c_str());
            }
            if (callbacks_.on_speech_token) {
                callbacks_.on_speech_token("", true);
            }
            return IZANAMI_ERR_INTERNAL;
        }
        n_decoded_prompt += chunk_len;
    }

    // Store evaluated prompt tokens so the next turn reuses unchanged prefix KV entries.
    last_prompt_tokens_.assign(prompt_tokens.begin(), prompt_tokens.end());

    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler* smpl = llama_sampler_chain_init(sparams);
    if (!smpl) {
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, reuse, model_label.c_str());
        }
        if (callbacks_.on_speech_token) {
            callbacks_.on_speech_token("", true);
        }
        return IZANAMI_ERR_INTERNAL;
    }

    if (agent_ui_mode) {
        llama_sampler* grammar_smpl = llama_sampler_init_grammar(vocab, ui_agent_bnf_grammar(), "root");
        if (grammar_smpl) {
            llama_sampler_chain_add(smpl, grammar_smpl);
        }
    }
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(kSamplerTopK));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(kSamplerTopP, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_min_p(kSamplerMinP, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(kSamplerTemp));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string reply;
    reply.reserve(512);
    char piece_buf[256];
    int32_t tok_count = 0;
    int32_t n_cur = total_prompt;
    int32_t rc = IZANAMI_OK;

    while (tok_count < kMaxGeneratedTokens && n_cur < n_ctx_) {
        if (interrupted_.load()) {
            break;
        }

        llama_token new_token = llama_sampler_sample(smpl, ctx_, -1);
        if (llama_vocab_is_eog(vocab, new_token)) {
            break;
        }

        std::string piece;
        int32_t n_bytes = llama_token_to_piece(vocab, new_token, piece_buf, static_cast<int32_t>(sizeof(piece_buf) - 1), 0, true);
        if (n_bytes > 0) {
            piece_buf[n_bytes] = '\0';
            piece.assign(piece_buf, static_cast<size_t>(n_bytes));
        } else if (n_bytes < 0) {
            const int32_t needed = -n_bytes;
            std::string dyn_buf(static_cast<size_t>(needed) + 1, '\0');
            const int32_t actual = llama_token_to_piece(vocab, new_token, dyn_buf.data(), needed, 0, true);
            if (actual > 0) {
                dyn_buf.resize(static_cast<size_t>(actual));
                piece = std::move(dyn_buf);
            }
        }

        if (!piece.empty()) {
            reply += piece;
            if (callbacks_.on_speech_token) {
                callbacks_.on_speech_token(piece.c_str(), false);
            }
        }

        ++tok_count;
        ++n_cur;
        const auto elapsed_ms = std::max<int64_t>(
            1, std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - start).count());
        const float live_tps = static_cast<float>(tok_count) * 1000.0f / static_cast<float>(elapsed_ms);
        tokens_per_sec_.store(live_tps);
        if (callbacks_.on_state_changed) {
            callbacks_.on_state_changed(AGENT_STATE_THINKING, live_tps, token_reuse, model_label.c_str());
        }

        llama_batch next_batch = llama_batch_get_one(&new_token, 1);
        if (llama_decode(ctx_, next_batch) != 0) {
            rc = IZANAMI_ERR_INTERNAL;
            break;
        }
    }

    llama_sampler_free(smpl);

    if (callbacks_.on_speech_token) {
        callbacks_.on_speech_token("", true);
    }

    const auto total_elapsed_ms = std::max<int64_t>(
        1, std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - start).count());
    const float final_tps = static_cast<float>(tok_count) * 1000.0f / static_cast<float>(total_elapsed_ms);
    tokens_per_sec_.store(final_tps);

    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(rc == IZANAMI_OK ? AGENT_STATE_IDLE : AGENT_STATE_ERROR,
                                    final_tps, token_reuse, model_label.c_str());
    }
    if (out_full_response) {
        *out_full_response = std::move(reply);
    }
    return rc;
#else
    (void)slot1_kernel;
    (void)slot2_blueprint;
    (void)slot3_swap_frame;
    (void)agent_ui_mode;
    if (out_full_response) out_full_response->clear();
    if (callbacks_.on_speech_token) {
        callbacks_.on_speech_token("", true);
    }
    if (callbacks_.on_state_changed) {
        callbacks_.on_state_changed(AGENT_STATE_ERROR, 0.0f, 0.0f, model_label.c_str());
    }
    return IZANAMI_ERR_MODEL_LOAD;
#endif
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
