#include "browser_agent_bridge.hpp"
#include "hw_affinity.hpp"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cstring>

namespace izanami {

namespace {
uint64_t now_ms_browser() noexcept {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
}

std::string to_lower_ascii(std::string_view sv) noexcept {
    std::string out;
    out.reserve(sv.size());
    for (char c : sv) {
        out.push_back(static_cast<char>(std::tolower(static_cast<unsigned char>(c))));
    }
    return out;
}

bool ends_with_ci(std::string_view s, std::string_view suffix) noexcept {
    if (s.size() < suffix.size()) return false;
    const size_t offset = s.size() - suffix.size();
    for (size_t i = 0; i < suffix.size(); ++i) {
        if (std::tolower(static_cast<unsigned char>(s[offset + i])) !=
            std::tolower(static_cast<unsigned char>(suffix[i]))) {
            return false;
        }
    }
    return true;
}
} // namespace

size_t BrowserAgentBridge::TransparentStringHash::operator()(std::string_view sv) const noexcept {
    uint64_t h = 14695981039346656037ULL;
    for (char c : sv) {
        h ^= static_cast<uint8_t>(c);
        h *= 1099511628211ULL;
    }
    return static_cast<size_t>(h);
}

BrowserAgentBridge::BrowserAgentBridge(SparseMmapArena& rag_arena,
                                       SwarmScratchPad& scratchpad) noexcept
    : rag_arena_(rag_arena), scratchpad_(scratchpad) {
    blocked_hosts_.insert("doubleclick.net");
    blocked_hosts_.insert("googlesyndication.com");
    blocked_hosts_.insert("googleadservices.com");
    blocked_hosts_.insert("google-analytics.com");
    blocked_hosts_.insert("googletagmanager.com");
    blocked_hosts_.insert("adservice.google.com");
    blocked_hosts_.insert("adnxs.com");
    blocked_hosts_.insert("criteo.com");
    blocked_hosts_.insert("outbrain.com");
    blocked_hosts_.insert("taboola.com");
    blocked_hosts_.insert("scorecardresearch.com");
    blocked_hosts_.insert("segment.io");
    blocked_hosts_.insert("mixpanel.com");
    blocked_hosts_.insert("hotjar.com");
    blocked_hosts_.insert("facebook.net");
    blocked_hosts_.insert("connect.facebook.net");
    blocked_hosts_.insert("analytics.tiktok.com");
    blocked_hosts_.insert("ads.twitter.com");
    blocked_hosts_.insert("moatads.com");
    blocked_hosts_.insert("pubmatic.com");
    blocked_hosts_.insert("rubiconproject.com");
    blocked_hosts_.insert("openx.net");
}

BrowserAgentBridge::~BrowserAgentBridge() noexcept {
    stop_worker_.store(true);
    if (prefetch_thread_.joinable()) {
        prefetch_thread_.join();
    }
}

void BrowserAgentBridge::set_command_callback(on_browser_command_fn cb) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    command_cb_ = cb;
}

int32_t BrowserAgentBridge::register_shared_arena_buffer(void* direct_ptr, size_t capacity) noexcept {
    if (!direct_ptr || capacity == 0) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    shared_arena_ptr_ = direct_ptr;
    shared_arena_cap_ = capacity;
    return IZANAMI_OK;
}

bool BrowserAgentBridge::contains_unresolved_vault_token(const std::string& text) noexcept {
    return text.find("{{VAULT:") != std::string::npos;
}

int32_t BrowserAgentBridge::dispatch(const browser_command_pod_t& cmd) noexcept {
    if (cmd.cmd == BROWSER_CMD_TYPE_SELECTOR && cmd.text_or_js) {
        if (contains_unresolved_vault_token(cmd.text_or_js)) {
            return IZANAMI_ERR_INVALID_ARG;
        }
    }
    if (cmd.cmd == BROWSER_CMD_NAVIGATE && cmd.url_or_selector) {
        const std::string low = to_lower_ascii(cmd.url_or_selector);
        if (low.rfind("javascript:", 0) == 0 || low.rfind("file:", 0) == 0 || low.rfind("data:", 0) == 0) {
            return IZANAMI_ERR_INVALID_ARG;
        }
    }
    on_browser_command_fn cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        cb = command_cb_;
    }
    if (!cb) return IZANAMI_ERR_NOT_INIT;
    cb(&cmd);
    return IZANAMI_OK;
}

int32_t BrowserAgentBridge::push_dom_snapshot(const char* url,
                                              const char* title,
                                              const char* clean_markdown,
                                              const char* interactive_elements_json,
                                              bool auto_ingest_rag) noexcept {
    if (!url || !clean_markdown) return IZANAMI_ERR_INVALID_ARG;

    DomSnapshot snap{};
    snap.timestamp_ms = now_ms_browser();
    snap.url = url;
    snap.title = title ? title : "";
    snap.clean_markdown = clean_markdown;
    snap.interactive_elements_json = interactive_elements_json ? interactive_elements_json : "[]";

    {
        std::lock_guard<std::mutex> lock(mutex_);
        last_snapshot_ = snap;
    }

    if (auto_ingest_rag && !snap.clean_markdown.empty()) {
        std::string record = "SOURCE_URL=" + snap.url +
                             "\nTITLE=" + snap.title +
                             "\nTS_MS=" + std::to_string(snap.timestamp_ms) +
                             "\n---\n" + snap.clean_markdown;
        rag_arena_.append(record, 0x0002u, nullptr);
        std::string note = "Indexed web page: " + (snap.title.empty() ? snap.url : snap.title);
        scratchpad_.post("web", fiber_id(), note.c_str());
    }
    return IZANAMI_OK;
}

std::string BrowserAgentBridge::extract_host(std::string_view url) noexcept {
    const size_t scheme_pos = url.find("://");
    size_t start = (scheme_pos == std::string_view::npos) ? 0 : scheme_pos + 3;
    size_t end = url.find_first_of("/?#:@", start);
    if (end == std::string_view::npos) end = url.size();
    return to_lower_ascii(url.substr(start, end - start));
}

bool BrowserAgentBridge::has_blocked_media_ext(std::string_view url) noexcept {
    const size_t q = url.find_first_of("?#");
    const std::string_view path = (q == std::string_view::npos) ? url : url.substr(0, q);
    return ends_with_ci(path, ".mp4") || ends_with_ci(path, ".webm") ||
           ends_with_ci(path, ".m3u8") || ends_with_ci(path, ".woff2") ||
           ends_with_ci(path, ".woff") || ends_with_ci(path, ".ttf") ||
           ends_with_ci(path, ".otf") || ends_with_ci(path, ".avi") ||
           ends_with_ci(path, ".mov");
}

bool BrowserAgentBridge::should_block_url(const char* url, bool is_bot_worker) const noexcept {
    if (!url || url[0] == '\0') return false;
    const std::string_view sv(url);
    const std::string host = extract_host(sv);
    if (host.empty()) return false;

    // Exact match or subdomain suffix check using zero-allocation string_view lookup.
    std::string_view cursor = host;
    while (!cursor.empty()) {
        if (blocked_hosts_.find(cursor) != blocked_hosts_.end()) {
            return true;
        }
        const size_t dot = cursor.find('.');
        if (dot == std::string_view::npos) break;
        cursor = cursor.substr(dot + 1);
    }

    if (is_bot_worker && has_blocked_media_ext(sv)) {
        return true;
    }
    return false;
}

std::string BrowserAgentBridge::strip_html_to_markdown(const std::string& html) noexcept {
    std::string out;
    out.reserve(html.size() / 2 + 16);
    bool in_tag = false;
    bool prev_space = false;
    for (size_t i = 0; i < html.size(); ++i) {
        const char c = html[i];
        if (c == '<') {
            in_tag = true;
            if (!prev_space && !out.empty()) {
                out.push_back(' ');
                prev_space = true;
            }
            continue;
        }
        if (c == '>') {
            in_tag = false;
            continue;
        }
        if (in_tag) continue;
        if (c == '\r' || c == '\n' || c == '\t' || c == ' ') {
            if (!prev_space && !out.empty()) {
                out.push_back(' ');
                prev_space = true;
            }
        } else {
            out.push_back(c);
            prev_space = false;
        }
    }
    return out;
}

void BrowserAgentBridge::queue_speculative_prefetch(const std::vector<std::string>& candidate_urls) noexcept {
    {
        std::lock_guard<std::mutex> lock(mutex_);
        const size_t limit = std::min<size_t>(candidate_urls.size(), 3);
        for (size_t i = 0; i < limit; ++i) {
            if (!candidate_urls[i].empty()) {
                prefetch_queue_.push_back(candidate_urls[i]);
            }
        }
    }
    if (!prefetch_thread_.joinable() && !stop_worker_.load()) {
        prefetch_thread_ = std::thread([this]() { run_prefetch_worker(); });
    }
}

void BrowserAgentBridge::run_prefetch_worker() noexcept {
    pin_current_thread(CoreCluster::EFFICIENCY_A55);
    while (!stop_worker_.load()) {
        std::string url;
        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (prefetch_queue_.empty()) break;
            url = std::move(prefetch_queue_.back());
            prefetch_queue_.pop_back();
        }
        if (should_block_url(url.c_str(), true)) continue;
        std::string note = "Prefetched candidate URL staged for instant read: " + url;
        scratchpad_.post("web", fiber_id(), note.c_str());
    }
}

DomSnapshot BrowserAgentBridge::last_snapshot() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return last_snapshot_;
}

} // namespace izanami
