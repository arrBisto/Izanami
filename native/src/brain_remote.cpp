#include "brain_remote.hpp"

#include <algorithm>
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

void BrainRemote::record_usage(uint64_t prompt_toks, uint64_t comp_toks) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    TokenLedgerFile& l = ledger_ ? *ledger_ : fallback_ledger_;
    l.session_prompt_tokens += prompt_toks;
    l.session_completion_tokens += comp_toks;
    l.all_time_prompt_tokens += prompt_toks;
    l.all_time_completion_tokens += comp_toks;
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
    record_usage(p_toks, c_toks);

    if (tok_cb) {
        tok_cb(response.c_str(), false);
        tok_cb("", true);
    }
    if (out_full_response) *out_full_response = response;
    if (state_cb) state_cb(AGENT_STATE_IDLE, 42.0f, 0.0f, "brain.remote");
    return IZANAMI_OK;
}

} // namespace izanami
