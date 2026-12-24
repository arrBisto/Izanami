#pragma once
#include "browser_agent_bridge.hpp"
#include "cli_anything_bridge.hpp"
#include "gotcha_guard.hpp"
#include "hippocampus_engine.hpp"
#include "izanami_c_abi.h"
#include "memory_arenas.hpp"
#include "swarm_scratchpad.hpp"
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <unordered_map>
#include <vector>

namespace izanami {

struct ResearchMissionRecord {
    std::string mission_id;
    std::string topic;
    int32_t max_pages = 5;
    int32_t pages_visited = 0;
    uint32_t rag_chunks_added = 0;
    bool synthesize_tool = false;
    bool active = false;
    bool completed = false;
    bool stopped = false;
    std::string phase = "IDLE";
    std::vector<std::string> visited_urls;
    std::string summary;
};

// Registered as research.deep_scaler inside Cordis-cpp.
// Orchestrates Search -> Read -> Verify -> Distill -> Self-Upgrade on CoreCluster::EFFICIENCY_A55.
class ResearchScaler {
public:
    ResearchScaler(BrowserAgentBridge& browser,
                   CliAnythingBridge& cli_anything,
                   GotchaGuard& gotchas,
                   HippocampusEngine& hippocampus,
                   SparseMmapArena& rag_arena,
                   SwarmScratchPad& scratchpad) noexcept;
    ~ResearchScaler() noexcept;

    ResearchScaler(const ResearchScaler&) = delete;
    ResearchScaler& operator=(const ResearchScaler&) = delete;

    void set_page0_callback(on_page0_updated_fn cb) noexcept;

    int32_t start_mission(const char* topic_or_goal,
                          int32_t max_pages,
                          bool synthesize_skill_or_cli,
                          char* out_mission_id,
                          size_t id_len) noexcept;
    int32_t get_status(const char* mission_id, char* out_status_json, size_t buf_len) const noexcept;
    void stop_mission(const char* mission_id) noexcept;

    static constexpr const char* fiber_id() noexcept { return "research.deep_scaler"; }

private:
    void execute_mission_worker(std::string mission_id) noexcept;
    static std::string json_escape(const std::string& s) noexcept;

    BrowserAgentBridge& browser_;
    CliAnythingBridge& cli_anything_;
    GotchaGuard& gotchas_;
    HippocampusEngine& hippocampus_;
    SparseMmapArena& rag_arena_;
    SwarmScratchPad& scratchpad_;

    mutable std::mutex mutex_;
    on_page0_updated_fn page0_cb_ = nullptr;
    std::unordered_map<std::string, ResearchMissionRecord> missions_;
    std::vector<std::thread> workers_;
    std::atomic<uint32_t> next_mission_seq_{1};
    std::atomic<bool> shutting_down_{false};
};

} // namespace izanami
