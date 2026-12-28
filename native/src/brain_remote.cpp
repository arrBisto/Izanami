#include "brain_remote.hpp"

#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <sys/mman.h>
#include <unistd.h>
#include <utility>
#include <vector>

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
        if (ftruncate(ledger_fd_, sizeof(TokenLedgerFile)) == 0) {
            void* p = mmap(nullptr, sizeof(TokenLedgerFile), PROT_READ | PROT_WRITE, MAP_SHARED, ledger_fd_, 0);
            if (p != MAP_FAILED) {
                ledger_ = static_cast<TokenLedgerFile*>(p);
                if (ledger_->magic != 0x495A4E544F4B454EULL) {
                    *ledger_ = fallback_ledger_;
                }
                return;
            }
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

namespace {
std::string json_escape_remote(const std::string& s) noexcept {
    std::string out;
    out.reserve(s.size() + 16);
    for (char c : s) {
        if (c == '\\') out += "\\\\";
        else if (c == '"') out += "\\\"";
        else if (c == '\n') out += "\\n";
        else if (c == '\r') out += "\\r";
        else if (c == '\t') out += "\\t";
        else out.push_back(c);
    }
    return out;
}

bool extract_json_string_after(const std::string& json, const char* key, std::string* out_val, size_t start_pos = 0) noexcept {
    if (!key || !out_val) return false;
    const size_t kpos = json.find(key, start_pos);
    if (kpos == std::string::npos) return false;
    size_t pos = json.find(':', kpos + std::strlen(key));
    if (pos == std::string::npos) return false;
    ++pos;
    while (pos < json.size() && (json[pos] == ' ' || json[pos] == '\t')) ++pos;
    if (pos >= json.size() || json[pos] != '"') return false;
    ++pos;
    std::string val;
    while (pos < json.size()) {
        const char ch = json[pos++];
        if (ch == '\\' && pos < json.size()) {
            const char esc = json[pos++];
            if (esc == 'n') val.push_back('\n');
            else if (esc == 'r') val.push_back('\r');
            else if (esc == 't') val.push_back('\t');
            else val.push_back(esc);
        } else if (ch == '"') {
            *out_val = std::move(val);
            return true;
        } else {
            val.push_back(ch);
        }
    }
    return false;
}

uint64_t extract_json_uint64_after(const std::string& json, const char* key) noexcept {
    if (!key) return 0ULL;
    const size_t kpos = json.find(key);
    if (kpos == std::string::npos) return 0ULL;
    size_t pos = json.find(':', kpos + std::strlen(key));
    if (pos == std::string::npos) return 0ULL;
    ++pos;
    while (pos < json.size() && (json[pos] == ' ' || json[pos] == '\t')) ++pos;
    if (pos >= json.size()) return 0ULL;
    char* endp = nullptr;
    const unsigned long long v = std::strtoull(json.c_str() + pos, &endp, 10);
    return (endp != json.c_str() + pos) ? static_cast<uint64_t>(v) : 0ULL;
}

#if defined(IZANAMI_WITH_CURL)
struct CurlStreamCtx {
    on_speech_token_fn tok_cb = nullptr;
    const std::vector<std::string>* secrets = nullptr;
    remote_provider_type_t provider = REMOTE_PROVIDER_OPENAI_COMPAT;
    std::string line_buf;
    std::string raw_body;
    std::string assembled_reply;
    uint64_t prompt_tokens = 0;
    uint64_t completion_tokens = 0;
    bool saw_sse = false;
};

void process_sse_line(CurlStreamCtx* ctx, const std::string& line) noexcept {
    if (!ctx) return;
    if (line.rfind("data:", 0) != 0) return;
    ctx->saw_sse = true;
    std::string payload = line.substr(5);
    while (!payload.empty() && (payload.front() == ' ' || payload.front() == '\t')) {
        payload.erase(payload.begin());
    }
    if (payload.empty() || payload == "[DONE]") return;

    const uint64_t pt = extract_json_uint64_after(payload,
        ctx->provider == REMOTE_PROVIDER_ANTHROPIC ? "\"input_tokens\"" : "\"prompt_tokens\"");
    const uint64_t ct = extract_json_uint64_after(payload,
        ctx->provider == REMOTE_PROVIDER_ANTHROPIC ? "\"output_tokens\"" : "\"completion_tokens\"");
    if (pt > 0) ctx->prompt_tokens = pt;
    if (ct > 0) ctx->completion_tokens = ct;

    std::string chunk;
    const size_t delta_pos = payload.find("\"delta\"");
    if (delta_pos != std::string::npos) {
        if (ctx->provider == REMOTE_PROVIDER_ANTHROPIC) {
            extract_json_string_after(payload, "\"text\"", &chunk, delta_pos);
        } else {
            extract_json_string_after(payload, "\"content\"", &chunk, delta_pos);
        }
    }
    if (!chunk.empty()) {
        if (ctx->secrets) {
            SecurityVault::scrub_secrets_from_response(&chunk, *ctx->secrets);
        }
        ctx->assembled_reply += chunk;
        if (ctx->tok_cb) {
            ctx->tok_cb(chunk.c_str(), false);
        }
    }
}

size_t curl_stream_write_cb(char* ptr, size_t size, size_t nmemb, void* userdata) noexcept {
    const size_t total = size * nmemb;
    auto* ctx = static_cast<CurlStreamCtx*>(userdata);
    if (!ctx || total == 0) return total;

    if (ctx->raw_body.size() < 262144) {
        ctx->raw_body.append(ptr, std::min<size_t>(total, 262144 - ctx->raw_body.size()));
    }
    ctx->line_buf.append(ptr, total);
    size_t nl = std::string::npos;
    while ((nl = ctx->line_buf.find('\n')) != std::string::npos) {
        std::string line = ctx->line_buf.substr(0, nl);
        if (!line.empty() && line.back() == '\r') line.pop_back();
        ctx->line_buf.erase(0, nl + 1);
        process_sse_line(ctx, line);
    }
    return total;
}
#endif
} // namespace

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

    if (rp.base_url.rfind("https://", 0) != 0) {
        if (state_cb) state_cb(AGENT_STATE_ERROR, 0.0f, 0.0f, "brain.remote");
        return IZANAMI_ERR_INVALID_ARG;
    }

    std::string auth_header = (rp.provider == REMOTE_PROVIDER_ANTHROPIC)
        ? ("x-api-key: {{VAULT:" + rp.vault_key_name + "}}")
        : ("Authorization: Bearer {{VAULT:" + rp.vault_key_name + "}}");
    std::vector<std::string> injected;
    if (!vault_.resolve_and_inject(&auth_header, &injected)) {
        if (state_cb) state_cb(AGENT_STATE_ERROR, 0.0f, 0.0f, "brain.remote");
        return IZANAMI_ERR_NOT_INIT;
    }

    if (state_cb) state_cb(AGENT_STATE_THINKING, 0.0f, 0.0f, "brain.remote");

#if defined(IZANAMI_WITH_CURL)
    const std::string sys = system_prompt ? system_prompt : "";
    const std::string usr = user_prompt ? user_prompt : "";

    std::string req_body;
    if (rp.provider == REMOTE_PROVIDER_ANTHROPIC) {
        req_body = "{\"model\":\"" + json_escape_remote(rp.model_name) +
                   "\",\"max_tokens\":1024,\"stream\":true,\"system\":\"" + json_escape_remote(sys) +
                   "\",\"messages\":[{\"role\":\"user\",\"content\":\"" + json_escape_remote(usr) + "\"}]}";
    } else {
        req_body = "{\"model\":\"" + json_escape_remote(rp.model_name) +
                   "\",\"stream\":true,\"messages\":[{\"role\":\"system\",\"content\":\"" +
                   json_escape_remote(sys) + "\"},{\"role\":\"user\",\"content\":\"" +
                   json_escape_remote(usr) + "\"}]}";
    }

    CURL* curl = curl_easy_init();
    if (!curl) {
        if (!auth_header.empty()) std::memset(auth_header.data(), 0, auth_header.size());
        if (state_cb) state_cb(AGENT_STATE_ERROR, 0.0f, 0.0f, "brain.remote");
        return IZANAMI_ERR_INTERNAL;
    }

    struct curl_slist* headers = nullptr;
    headers = curl_slist_append(headers, "Content-Type: application/json");
    headers = curl_slist_append(headers, "Accept: text/event-stream, application/json");
    headers = curl_slist_append(headers, auth_header.c_str());
    if (rp.provider == REMOTE_PROVIDER_ANTHROPIC) {
        headers = curl_slist_append(headers, "anthropic-version: 2023-06-01");
    }

    CurlStreamCtx ctx{};
    ctx.tok_cb = tok_cb;
    ctx.secrets = &injected;
    ctx.provider = rp.provider;

    curl_easy_setopt(curl, CURLOPT_URL, rp.base_url.c_str());
    curl_easy_setopt(curl, CURLOPT_HTTPHEADER, headers);
    curl_easy_setopt(curl, CURLOPT_POST, 1L);
    curl_easy_setopt(curl, CURLOPT_POSTFIELDS, req_body.c_str());
    curl_easy_setopt(curl, CURLOPT_POSTFIELDSIZE, static_cast<long>(req_body.size()));
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYPEER, 1L);
    curl_easy_setopt(curl, CURLOPT_SSL_VERIFYHOST, 2L);
    curl_easy_setopt(curl, CURLOPT_CONNECTTIMEOUT, 15L);
    curl_easy_setopt(curl, CURLOPT_TIMEOUT, 120L);
    curl_easy_setopt(curl, CURLOPT_WRITEFUNCTION, curl_stream_write_cb);
    curl_easy_setopt(curl, CURLOPT_WRITEDATA, &ctx);

    const CURLcode res = curl_easy_perform(curl);
    long http_code = 0;
    curl_easy_getinfo(curl, CURLINFO_RESPONSE_CODE, &http_code);
    curl_slist_free_all(headers);
    curl_easy_cleanup(curl);

    // Wipe decrypted secret material immediately after HTTP request finishes.
    if (!auth_header.empty()) std::memset(auth_header.data(), 0, auth_header.size());
    for (std::string& s : injected) {
        if (!s.empty()) std::memset(s.data(), 0, s.size());
    }

    if (!ctx.line_buf.empty()) {
        process_sse_line(&ctx, ctx.line_buf);
    }

    if (res != CURLE_OK || http_code < 200 || http_code >= 300) {
        std::string err_msg = (res != CURLE_OK)
            ? (std::string("HTTPS request failed: ") + curl_easy_strerror(res))
            : ("Remote HTTP " + std::to_string(http_code));
        SecurityVault::scrub_secrets_from_response(&err_msg, injected);
        if (tok_cb) tok_cb("", true);
        if (out_full_response) *out_full_response = err_msg;
        if (state_cb) state_cb(AGENT_STATE_ERROR, 0.0f, 0.0f, "brain.remote");
        return IZANAMI_ERR_INTERNAL;
    }

    // Fallback parse for non-SSE JSON API responses.
    if (!ctx.saw_sse && !ctx.raw_body.empty()) {
        std::string content;
        if (rp.provider == REMOTE_PROVIDER_ANTHROPIC) {
            extract_json_string_after(ctx.raw_body, "\"text\"", &content);
        } else {
            const size_t msg_pos = ctx.raw_body.find("\"message\"");
            if (!extract_json_string_after(ctx.raw_body, "\"content\"", &content, msg_pos == std::string::npos ? 0 : msg_pos)) {
                extract_json_string_after(ctx.raw_body, "\"content\"", &content, 0);
            }
        }
        SecurityVault::scrub_secrets_from_response(&content, injected);
        if (!content.empty()) {
            ctx.assembled_reply = std::move(content);
            if (tok_cb) tok_cb(ctx.assembled_reply.c_str(), false);
        }
        ctx.prompt_tokens = extract_json_uint64_after(ctx.raw_body,
            rp.provider == REMOTE_PROVIDER_ANTHROPIC ? "\"input_tokens\"" : "\"prompt_tokens\"");
        ctx.completion_tokens = extract_json_uint64_after(ctx.raw_body,
            rp.provider == REMOTE_PROVIDER_ANTHROPIC ? "\"output_tokens\"" : "\"completion_tokens\"");
    }

    SecurityVault::scrub_secrets_from_response(&ctx.assembled_reply, injected);
    const uint64_t p_toks = (ctx.prompt_tokens > 0) ? ctx.prompt_tokens : ((sys.size() + usr.size()) / 4 + 1);
    const uint64_t c_toks = (ctx.completion_tokens > 0) ? ctx.completion_tokens : (ctx.assembled_reply.size() / 4 + 1);
    record_usage(rp.provider, p_toks, c_toks);

    {
        std::lock_guard<std::mutex> lock(mutex_);
        if (ledger_ && ledger_ != &fallback_ledger_) {
            msync(ledger_, sizeof(TokenLedgerFile), MS_ASYNC);
        }
    }

    if (tok_cb) tok_cb("", true);
    if (out_full_response) *out_full_response = ctx.assembled_reply;
    if (state_cb) state_cb(AGENT_STATE_IDLE, static_cast<float>(c_toks), 0.0f, "brain.remote");
    return IZANAMI_OK;
#else
    (void)system_prompt;
    (void)user_prompt;
    if (!auth_header.empty()) std::memset(auth_header.data(), 0, auth_header.size());
    for (std::string& s : injected) {
        if (!s.empty()) std::memset(s.data(), 0, s.size());
    }
    if (out_full_response) out_full_response->clear();
    if (tok_cb) tok_cb("", true);
    if (state_cb) state_cb(AGENT_STATE_ERROR, 0.0f, 0.0f, "brain.remote");
    return IZANAMI_ERR_INTERNAL;
#endif
}

} // namespace izanami
