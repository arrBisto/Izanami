#pragma once
#include "izanami_c_abi.h"
#include "memory_arenas.hpp"
#include "swarm_scratchpad.hpp"
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <string_view>
#include <thread>
#include <unordered_set>
#include <vector>

namespace izanami {

struct DomSnapshot {
    uint64_t timestamp_ms = 0;
    std::string url;
    std::string title;
    std::string clean_markdown;
    std::string interactive_elements_json;
};

class IBrowserBridge {
public:
    virtual ~IBrowserBridge() noexcept = default;
    virtual int32_t dispatch(const browser_command_pod_t& cmd) noexcept = 0;
    virtual int32_t push_dom_snapshot(const char* url,
                                      const char* title,
                                      const char* clean_markdown,
                                      const char* interactive_elements_json,
                                      bool auto_ingest_rag) noexcept = 0;
    virtual bool should_block_url(const char* url, bool is_bot_worker) const noexcept = 0;
};

// Registered as browser.agent inside Cordis-cpp.
// Provides zero-bloat DOM distillation, vault-secret guard, native ad/tracker + bot media blocker,
// zero-copy DirectByteBuffer arena registration, and A55 speculative link prefetching.
class BrowserAgentBridge final : public IBrowserBridge {
public:
    BrowserAgentBridge(SparseMmapArena& rag_arena, SwarmScratchPad& scratchpad) noexcept;
    ~BrowserAgentBridge() noexcept override;

    BrowserAgentBridge(const BrowserAgentBridge&) = delete;
    BrowserAgentBridge& operator=(const BrowserAgentBridge&) = delete;

    void set_command_callback(on_browser_command_fn cb) noexcept;
    int32_t register_shared_arena_buffer(void* direct_ptr, size_t capacity) noexcept;

    int32_t dispatch(const browser_command_pod_t& cmd) noexcept override;
    int32_t push_dom_snapshot(const char* url,
                              const char* title,
                              const char* clean_markdown,
                              const char* interactive_elements_json,
                              bool auto_ingest_rag) noexcept override;
    bool should_block_url(const char* url, bool is_bot_worker) const noexcept override;

    void queue_speculative_prefetch(const std::vector<std::string>& candidate_urls) noexcept;
    DomSnapshot last_snapshot() const noexcept;
    static bool contains_unresolved_vault_token(const std::string& text) noexcept;
    static std::string strip_html_to_markdown(const std::string& html) noexcept;

    static constexpr const char* fiber_id() noexcept { return "browser.agent"; }

private:
    struct TransparentStringHash {
        using is_transparent = void;
        size_t operator()(std::string_view sv) const noexcept;
    };
    struct TransparentStringEq {
        using is_transparent = void;
        bool operator()(std::string_view a, std::string_view b) const noexcept { return a == b; }
    };

    static std::string extract_host(std::string_view url) noexcept;
    static bool has_blocked_media_ext(std::string_view url) noexcept;
    void run_prefetch_worker() noexcept;

    SparseMmapArena& rag_arena_;
    SwarmScratchPad& scratchpad_;
    mutable std::mutex mutex_;
    on_browser_command_fn command_cb_ = nullptr;
    void* shared_arena_ptr_ = nullptr;
    size_t shared_arena_cap_ = 0;
    DomSnapshot last_snapshot_{};

    std::unordered_set<std::string, TransparentStringHash, TransparentStringEq> blocked_hosts_;
    std::vector<std::string> prefetch_queue_;
    std::atomic<bool> stop_worker_{false};
    std::thread prefetch_thread_;
};

} // namespace izanami
