#pragma once
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>

namespace izanami {

struct MappedArtifact {
    void* ptr = nullptr;
    size_t size = 0;
    int fd = -1;
    std::string stage_id;
    std::string artifact_path;
};

class ExclusiveScheduler {
public:
    ExclusiveScheduler() noexcept = default;
    ~ExclusiveScheduler() noexcept;

    ExclusiveScheduler(const ExclusiveScheduler&) = delete;
    ExclusiveScheduler& operator=(const ExclusiveScheduler&) = delete;

    // Sticky-LRU single-resource stage acquisition.
    // Returns IZANAMI_OK. out_reused is true when 0ms hot reuse occurred.
    int32_t acquire_stage(const char* stage_id, const char* artifact_path, bool* out_reused) noexcept;
    void release_current() noexcept;

    // Elastic Home-Base Hot-Swap: remember the connected default model and automatically
    // restore it after specialized tasks settle (unmapping specialized weights via MADV_DONTNEED).
    void set_default_home_model(const char* stage_id,
                                const char* artifact_path,
                                const char* mmproj_path = nullptr) noexcept;
    void clear_default_home_model() noexcept;
    bool has_default_home_model() const noexcept;
    std::string default_home_model() const noexcept;
    std::string default_home_mmproj() const noexcept;
    int32_t on_task_settled(bool* out_restored = nullptr) noexcept;

    // LIFO RAII guard for specialized tasks: acquires stage on entry, unmaps via MADV_DONTNEED
    // on exit, and automatically restores default_home_model when the guard unwinds.
    class ResourceGuard {
    public:
        ResourceGuard(ExclusiveScheduler& scheduler,
                      const char* specialized_stage_id,
                      const char* specialized_artifact_path) noexcept;
        ~ResourceGuard() noexcept;

        ResourceGuard(const ResourceGuard&) = delete;
        ResourceGuard& operator=(const ResourceGuard&) = delete;

        bool acquired() const noexcept { return acquired_; }
        bool reused() const noexcept { return reused_; }
        void settle() noexcept;

    private:
        ExclusiveScheduler& scheduler_;
        bool acquired_ = false;
        bool reused_ = false;
        bool settled_ = false;
    };

    bool is_busy() const noexcept;
    bool is_stage_active(const char* stage_id) const noexcept;
    std::string active_stage_id() const noexcept;
    std::string active_artifact_path() const noexcept;
    size_t active_mapped_bytes() const noexcept;

private:
    void unmap_current_locked() noexcept;
    void map_artifact_locked(const char* stage_id, const char* artifact_path) noexcept;

    mutable std::mutex mutex_;
    MappedArtifact current_{};
    bool active_ = false;
    std::string default_home_stage_id_;
    std::string default_home_model_;
    std::string default_home_mmproj_;
};

} // namespace izanami
