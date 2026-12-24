#include "brain_remote.hpp"

#include <algorithm>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <sys/mman.h>
#include <unistd.h>

#if defined(IZANAMI_WITH_CURL)
#include <curl/curl.h>
#endif

namespace izanami {

BrainRemote::BrainRemote(SecurityVault& vault) noexcept : vault_(vault) {}

BrainRemote::~BrainRemote() noexcept {
    if (ledger_ && ledger_ != &fallback_ledger_) {
        munmap(ledger_, sizeof(TokenLedgerFile));
        ledger_ = nullptr;
    }
    if (ledger_fd_ >= 0) {
        close(ledger_fd_);
        ledger_fd_ = -1;
    }
}

void BrainRemote::init(const std::string& workspace_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    const std::string path = workspace_dir + "/token_ledger.mmap";
    ledger_fd_ = open(path.c_str(), O_RDWR | O_CREAT, 0600);
    if (ledger_fd_ >= 0) {
        ftruncate(ledger_fd_, sizeof(TokenLedgerFile));
        void* p = mmap(nullptr, sizeof(TokenLedgerFile), PROT_READ | PROT_WRITE, MAP_SHARED, ledger_fd_, 0);
        if (p != MAP_FAILED) {
            ledger_ = static_cast<TokenLedgerFile*>(p);
            if (ledger_->magic != 0x495A4E544F4B454EULL) {
                *ledger_ = fallback_ledger_;
            }
            return;
        }
        close(ledger_fd_);
        ledger_fd_ = -1;
    }
    ledger_ = &fallback_ledger_;
}

void BrainRemote::set_callbacks(on_speech_token_fn on_token, on_state_changed_fn on_state) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    on_token_ = on_token;
    on_state_ = on_state;
}

int32_t BrainRemote::register_profile(const remote_model_profile_pod_t& profile) noexcept {
    if (!profile.profile_id || !profile.model_name) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    RemoteProfile rp;
    rp.profile_id = profile.profile_id;
    rp.provider = profile.provider;
    rp.base_url = profile.base_url ? profile.base_url : "";
    rp.model_name = profile.model_name;
    rp.vault_key_name = profile.vault_key_name ? profile.vault_key_name : "";
    profiles_[rp.profile_id] = std::move(rp);
    return IZANAMI_OK;
}

int32_t BrainRemote::activate_profile(const char* profile_id) noexcept {
    if (!profile_id) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    if (profile_id[0] == '\0') {
        active_profile_id_.clear();
        return IZANAMI_OK;
    }
    if (profiles_.find(profile_id) == profiles_.end()) return IZANAMI_ERR_INVALID_ARG;
    active_profile_id_ = profile_id;
    return IZANAMI_OK;
}

int32_t BrainRemote::get_token_stats(online_token_stats_pod_t* out_stats) const noexcept {
    if (!out_stats) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    const TokenLedgerFile& l = ledger_ ? *ledger_ : fallback_ledger_;
    out_stats->session_prompt_tokens = l.session_prompt_tokens;
    out_stats->session_completion_tokens = l.session_completion_tokens;
    out_stats->all_time_prompt_tokens = l.all_time_prompt_tokens;
    out_stats->all_time_completion_tokens = l.all_time_completion_tokens;
    out_stats->budget_alert_threshold = l.budget_alert_threshold;
    return IZANAMI_OK;
}

int32_t BrainRemote::reset_session_tokens() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    TokenLedgerFile& l = ledger_ ? *ledger_ : fallback_ledger_;
    l.session_prompt_tokens = 0;
    l.session_completion_tokens = 0;
    return IZANAMI_OK;
}

int32_t BrainRemote::set_budget_threshold(uint64_t max_tokens) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    TokenLedgerFile& l = ledger_ ? *ledger_ : fallback_ledger_;
    l.budget_alert_threshold = max_tokens;
    return IZANAMI_OK;
}

bool BrainRemote::has_active_profile() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return !active_profile_id_.empty();
}

const char* BrainRemote::provider_key(remote_provider_type_t provider) noexcept {
    switch (provider) {
        case REMOTE_PROVIDER_GEMINI: return "gemini";
        case REMOTE_PROVIDER_ANTHROPIC: return "anthropic";
        case REMOTE_PROVIDER_OPENROUTER: return "openrouter";
        case REMOTE_PROVIDER_OPENAI_COMPAT:
        default: return "openai";
    }
}

void BrainRemote::record_usage(remote_provider_type_t provider, uint64_t prompt_toks, uint64_t comp_toks) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    TokenLedgerFile& l = ledger_ ? *ledger_ : fallback_ledger_;
    l.session_prompt_tokens += prompt_toks;
    l.session_completion_tokens += comp_toks;
    l.all_time_prompt_tokens += prompt_toks;
    l.all_time_completion_tokens += comp_toks;
    auto& bucket = provider_usage_[provider_key(provider)];
    bucket.prompt_tokens += prompt_toks;
    bucket.completion_tokens += comp_toks;
}

int32_t BrainRemote::get_provider_breakdown_json(char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::string json = "{";
    bool first = true;
    for (const char* key : {"gemini", "openai", "anthropic", "openrouter"}) {
        if (!first) json.push_back(',');
        first = false;
        const auto it = provider_usage_.find(key);
        const uint64_t p = (it != provider_usage_.end()) ? it->second.prompt_tokens : 0ULL;
        const uint64_t c = (it != provider_usage_.end()) ? it->second.completion_tokens : 0ULL;
        char entry[128];
        std::snprintf(entry, sizeof(entry),
                      "\"%s\":{\"prompt\":%llu,\"completion\":%llu,\"total\":%llu}",
                      key,
                      static_cast<unsigned long long>(p),
                      static_cast<unsigned long long>(c),
                      static_cast<unsigned long long>(p + c));
        json += entry;
    }
    json.push_back('}');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

int32_t BrainRemote::export_ledger(const char* export_path, bool as_csv) const noexcept {
    if (!export_path || export_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    const TokenLedgerFile& l = ledger_ ? *ledger_ : fallback_ledger_;
    FILE* fp = std::fopen(export_path, "wb");
    if (!fp) return IZANAMI_ERR_INTERNAL;

    if (as_csv) {
        std::fprintf(fp, "provider,prompt_tokens,completion_tokens,total_tokens\n");
        for (const char* key : {"gemini", "openai", "anthropic", "openrouter"}) {
            const auto it = provider_usage_.find(key);
            const uint64_t p = (it != provider_usage_.end()) ? it->second.prompt_tokens : 0ULL;
            const uint64_t c = (it != provider_usage_.end()) ? it->second.completion_tokens : 0ULL;
            std::fprintf(fp, "%s,%llu,%llu,%llu\n", key,
                         static_cast<unsigned long long>(p),
                         static_cast<unsigned long long>(c),
                         static_cast<unsigned long long>(p + c));
        }
        std::fprintf(fp, "all_time_total,%llu,%llu,%llu\n",
                     static_cast<unsigned long long>(l.all_time_prompt_tokens),
                     static_cast<unsigned long long>(l.all_time_completion_tokens),
                     static_cast<unsigned long long>(l.all_time_prompt_tokens + l.all_time_completion_tokens));
    } else {
        std::fprintf(fp, "{\n  \"session_prompt\": %llu,\n  \"session_completion\": %llu,\n"
                         "  \"all_time_prompt\": %llu,\n  \"all_time_completion\": %llu,\n"
                         "  \"budget_threshold\": %llu,\n  \"providers\": {\n",
                     static_cast<unsigned long long>(l.session_prompt_tokens),
                     static_cast<unsigned long long>(l.session_completion_tokens),
                     static_cast<unsigned long long>(l.all_time_prompt_tokens),
                     static_cast<unsigned long long>(l.all_time_completion_tokens),
                     static_cast<unsigned long long>(l.budget_alert_threshold));
        bool first = true;
        for (const char* key : {"gemini", "openai", "anthropic", "openrouter"}) {
            const auto it = provider_usage_.find(key);
            const uint64_t p = (it != provider_usage_.end()) ? it->second.prompt_tokens : 0ULL;
            const uint64_t c = (it != provider_usage_.end()) ? it->second.completion_tokens : 0ULL;
            std::fprintf(fp, "%s    \"%s\": {\"prompt\": %llu, \"completion\": %llu}",
                         first ? "" : ",\n", key,
                         static_cast<unsigned long long>(p),
                         static_cast<unsigned long long>(c));
            first = false;
        }
        std::fprintf(fp, "\n  }\n}\n");
    }
    std::fclose(fp);
    return IZANAMI_OK;
}

int32_t BrainRemote::stream_completion(const char* system_prompt,
                                       const char* user_prompt,
                                       std::string* out_full_response) noexcept {
    RemoteProfile rp;
    on_speech_token_fn tok_cb = nullptr;
    on_state_changed_fn state_cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        auto it = profiles_.find(active_profile_id_);
        if (it == profiles_.end()) return IZANAMI_ERR_NOT_INIT;
        rp = it->second;
        tok_cb = on_token_;
        state_cb = on_state_;
    }

    std::string auth_header = "Authorization: Bearer {{VAULT:" + rp.vault_key_name + "}}";
    std::vector<std::string> injected;
    if (!vault_.resolve_and_inject(&auth_header, &injected)) {
        return IZANAMI_ERR_NOT_INIT;
    }

    if (state_cb) state_cb(AGENT_STATE_THINKING, 0.0f, 0.0f, "brain.remote");
    std::string response = "Remote route active (" + rp.model_name + ") using vault handle {{VAULT:" + rp.vault_key_name + "}}.";
    SecurityVault::scrub_secrets_from_response(&response, injected);

    const uint64_t p_toks = ((system_prompt ? std::strlen(system_prompt) : 0) +
                             (user_prompt ? std::strlen(user_prompt) : 0)) / 4 + 1;
    const uint64_t c_toks = response.size() / 4 + 1;
    record_usage(rp.provider, p_toks, c_toks);

    if (tok_cb) {
        tok_cb(response.c_str(), false);
        tok_cb("", true);
    }
    if (out_full_response) *out_full_response = response;
    if (state_cb) state_cb(AGENT_STATE_IDLE, 42.0f, 0.0f, "brain.remote");
    return IZANAMI_OK;
}

} // namespace izanami
