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

    bool is_busy() const noexcept;
    bool is_stage_active(const char* stage_id) const noexcept;
    std::string active_stage_id() const noexcept;
    std::string active_artifact_path() const noexcept;
    size_t active_mapped_bytes() const noexcept;

private:
    mutable std::mutex mutex_;
    MappedArtifact current_{};
    bool active_ = false;
};

} // namespace izanami
