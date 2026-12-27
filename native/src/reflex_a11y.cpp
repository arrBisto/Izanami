#include "reflex_a11y.hpp"

#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <sstream>
#include <utility>

namespace izanami {

int32_t ReflexA11y::push_screen_state(const char* foreground_pkg,
                                      const ui_node_pod_t* nodes,
                                      size_t node_count) noexcept {
    std::vector<PrunedUiNode> pruned;
    pruned.reserve(kMaxPrunedNodes);

    for (size_t i = 0; i < node_count && pruned.size() < kMaxPrunedNodes; ++i) {
        const ui_node_pod_t& n = nodes[i];
        const bool clickable = (n.flags & 0x1u) != 0;
        const bool editable = (n.flags & 0x2u) != 0;
        const bool scrollable = (n.flags & 0x4u) != 0;
        const bool has_text = n.text && n.text[0] != '\0';
        const bool has_desc = n.content_desc && n.content_desc[0] != '\0';
        const bool valid_bounds = (n.right > n.left) && (n.bottom > n.top);

        if (!valid_bounds) continue;
        if (!clickable && !editable && !scrollable && !has_text && !has_desc) continue;

        PrunedUiNode out;
        out.index = static_cast<int32_t>(pruned.size() + 1);
        out.id = n.id;
        out.cx = (n.left + n.right) / 2;
        out.cy = (n.top + n.bottom) / 2;
        out.flags = n.flags;
        out.label = has_text ? n.text : (has_desc ? n.content_desc : (n.view_id ? n.view_id : ""));
        if (out.label.size() > 48) out.label.resize(48);
        out.kind = editable ? "input" : (clickable ? "btn" : (scrollable ? "scroll" : "txt"));
        pruned.push_back(std::move(out));
    }

    {
        std::lock_guard<std::mutex> lock(mutex_);
        foreground_pkg_ = foreground_pkg ? foreground_pkg : "";
        pruned_nodes_ = std::move(pruned);
        ++seq_;
    }
    cv_.notify_all();
    return IZANAMI_OK;
}

bool ReflexA11y::wait_for_ui_update(uint64_t since_seq, uint32_t timeout_ms) noexcept {
    std::unique_lock<std::mutex> lock(mutex_);
    return cv_.wait_for(lock, std::chrono::milliseconds(timeout_ms), [&]() {
        return seq_ > since_seq;
    });
}

std::string ReflexA11y::format_compact_node_list() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    std::string out = "PKG: " + foreground_pkg_ + "\n";
    char line[160];
    for (const auto& n : pruned_nodes_) {
        std::snprintf(line, sizeof(line), "[%d] \"%s\" (%s, %d,%d)\n",
                      n.index, n.label.c_str(), n.kind.c_str(), n.cx, n.cy);
        out += line;
    }
    return out;
}

std::string ReflexA11y::foreground_package() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return foreground_pkg_;
}

uint64_t ReflexA11y::sequence() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return seq_;
}

bool ReflexA11y::resolve_node_center(int32_t display_index, float* out_x, float* out_y) const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    for (const auto& n : pruned_nodes_) {
        if (n.index == display_index) {
            if (out_x) *out_x = static_cast<float>(n.cx);
            if (out_y) *out_y = static_cast<float>(n.cy);
            return true;
        }
    }
    return false;
}

bool ReflexA11y::parse_action_line(const std::string& line,
                                   agent_action_pod_t* out_action,
                                   std::string* out_payload_storage) const noexcept {
    if (!out_action) return false;
    *out_action = agent_action_pod_t{};
    if (line.rfind("BACK", 0) == 0) {
        out_action->type = ACTION_GLOBAL_BACK;
        return true;
    }
    if (line.rfind("HOME", 0) == 0) {
        out_action->type = ACTION_GLOBAL_HOME;
        return true;
    }
    if (line.rfind("TAP ", 0) == 0) {
        const int32_t idx = static_cast<int32_t>(std::strtol(line.c_str() + 4, nullptr, 10));
        float cx = 0.0f;
        float cy = 0.0f;
        if (!resolve_node_center(idx, &cx, &cy)) return false;
        out_action->type = ACTION_TAP;
        out_action->x1 = cx;
        out_action->y1 = cy;
        out_action->duration_ms = 60;
        return true;
    }
    if (line.rfind("TYPE ", 0) == 0 && out_payload_storage) {
        char* end_idx = nullptr;
        const int32_t idx = static_cast<int32_t>(std::strtol(line.c_str() + 5, &end_idx, 10));
        float cx = 0.0f;
        float cy = 0.0f;
        if (!resolve_node_center(idx, &cx, &cy)) return false;
        const size_t q1 = line.find('"', static_cast<size_t>(end_idx - line.c_str()));
        const size_t q2 = (q1 != std::string::npos) ? line.find('"', q1 + 1) : std::string::npos;
        if (q1 == std::string::npos || q2 == std::string::npos) return false;
        *out_payload_storage = line.substr(q1 + 1, q2 - q1 - 1);
        out_action->type = ACTION_INPUT_TEXT;
        out_action->x1 = cx;
        out_action->y1 = cy;
        out_action->text_payload = out_payload_storage->c_str();
        return true;
    }
    if (line.rfind("SWIPE ", 0) == 0) {
        out_action->type = ACTION_SWIPE;
        out_action->duration_ms = 260;
        if (line.find("UP") != std::string::npos) {
            out_action->x1 = 540.0f; out_action->y1 = 1700.0f;
            out_action->x2 = 540.0f; out_action->y2 = 600.0f;
        } else if (line.find("DOWN") != std::string::npos) {
            out_action->x1 = 540.0f; out_action->y1 = 600.0f;
            out_action->x2 = 540.0f; out_action->y2 = 1700.0f;
        } else if (line.find("LEFT") != std::string::npos) {
            out_action->x1 = 900.0f; out_action->y1 = 1200.0f;
            out_action->x2 = 180.0f; out_action->y2 = 1200.0f;
        } else {
            out_action->x1 = 180.0f; out_action->y1 = 1200.0f;
            out_action->x2 = 900.0f; out_action->y2 = 1200.0f;
        }
        return true;
    }
    return false;
}

} // namespace izanami
