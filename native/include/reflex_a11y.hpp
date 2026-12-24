#pragma once
#include "izanami_c_abi.h"
#include <condition_variable>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct PrunedUiNode {
    int32_t index = 0;
    int32_t id = 0;
    int32_t cx = 0;
    int32_t cy = 0;
    uint32_t flags = 0;
    std::string label;
    std::string kind;
};

class ReflexA11y {
public:
    static constexpr size_t kMaxPrunedNodes = 40;

    int32_t push_screen_state(const char* foreground_pkg,
                              const ui_node_pod_t* nodes,
                              size_t node_count) noexcept;

    // Waits up to timeout_ms for a new debounced UI event (16ms frame cadence).
    bool wait_for_ui_update(uint64_t since_seq, uint32_t timeout_ms) noexcept;

    std::string format_compact_node_list() const noexcept;
    std::string foreground_package() const noexcept;
    uint64_t sequence() const noexcept;
    bool resolve_node_center(int32_t display_index, float* out_x, float* out_y) const noexcept;

    // Parses one BNF UI action line into agent_action_pod_t.
    bool parse_action_line(const std::string& line,
                           agent_action_pod_t* out_action,
                           std::string* out_payload_storage) const noexcept;

private:
    mutable std::mutex mutex_;
    std::condition_variable cv_;
    uint64_t seq_ = 0;
    std::string foreground_pkg_;
    std::vector<PrunedUiNode> pruned_nodes_;
};

} // namespace izanami
