#pragma once
#include "izanami_c_abi.h"
#include "security_vault.hpp"
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_map>

namespace izanami {

struct RemoteProfile {
    std::string profile_id;
    remote_provider_type_t provider = REMOTE_PROVIDER_OPENAI_COMPAT;
    std::string base_url;
    std::string model_name;
    std::string vault_key_name;
};

struct TokenLedgerFile {
    uint64_t magic;
    uint64_t session_prompt_tokens;
    uint64_t session_completion_tokens;
    uint64_t all_time_prompt_tokens;
    uint64_t all_time_completion_tokens;
    uint64_t budget_alert_threshold;
};

struct ProviderUsage {
    uint64_t prompt_tokens = 0;
    uint64_t completion_tokens = 0;
};

class BrainRemote {
public:
    explicit BrainRemote(SecurityVault& vault) noexcept;
    ~BrainRemote() noexcept;

    void init(const std::string& workspace_dir) noexcept;
    void set_callbacks(on_speech_token_fn on_token, on_state_changed_fn on_state) noexcept;

    int32_t register_profile(const remote_model_profile_pod_t& profile) noexcept;
    int32_t activate_profile(const char* profile_id) noexcept;
    int32_t get_token_stats(online_token_stats_pod_t* out_stats) const noexcept;
    int32_t reset_session_tokens() noexcept;
    int32_t set_budget_threshold(uint64_t max_tokens) noexcept;
    int32_t get_provider_breakdown_json(char* out_json_buf, size_t buf_len) const noexcept;
    int32_t export_ledger(const char* export_path, bool as_csv) const noexcept;

    bool has_active_profile() const noexcept;
    int32_t stream_completion(const char* system_prompt,
                              const char* user_prompt,
                              std::string* out_full_response) noexcept;

private:
    void record_usage(remote_provider_type_t provider, uint64_t prompt_toks, uint64_t comp_toks) noexcept;
    static const char* provider_key(remote_provider_type_t provider) noexcept;

    SecurityVault& vault_;
    on_speech_token_fn on_token_ = nullptr;
    on_state_changed_fn on_state_ = nullptr;
    mutable std::mutex mutex_;
    std::unordered_map<std::string, RemoteProfile> profiles_;
    std::unordered_map<std::string, ProviderUsage> provider_usage_;
    std::string active_profile_id_;
    int ledger_fd_ = -1;
    TokenLedgerFile* ledger_ = nullptr;
    TokenLedgerFile fallback_ledger_{0x495A4E544F4B454EULL, 0, 0, 0, 0, 250000};
};

} // namespace izanami
