#include "exclusive_scheduler.hpp"
#include "hw_affinity.hpp"

#include <fcntl.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

namespace izanami {

ExclusiveScheduler::~ExclusiveScheduler() noexcept {
    release_current();
}

void ExclusiveScheduler::unmap_current_locked() noexcept {
    if (current_.ptr && current_.size > 0) {
        madvise(current_.ptr, current_.size, MADV_DONTNEED);
        munmap(current_.ptr, current_.size);
        current_.ptr = nullptr;
        current_.size = 0;
    }
    if (current_.fd >= 0) {
        close(current_.fd);
        current_.fd = -1;
    }
    current_.stage_id.clear();
    current_.artifact_path.clear();
    active_ = false;
}

void ExclusiveScheduler::map_artifact_locked(const char* stage_id, const char* artifact_path) noexcept {
    if (!stage_id || !artifact_path || stage_id[0] == '\0' || artifact_path[0] == '\0') {
        return;
    }
    pin_current_thread(CoreCluster::PERFORMANCE_X1);

    const int fd = open(artifact_path, O_RDONLY);
    if (fd >= 0) {
        struct stat st{};
        if (fstat(fd, &st) == 0 && st.st_size > 0) {
            void* mapped = mmap(nullptr, static_cast<size_t>(st.st_size), PROT_READ, MAP_PRIVATE, fd, 0);
            if (mapped != MAP_FAILED) {
                madvise(mapped, static_cast<size_t>(st.st_size), MADV_WILLNEED);
                current_.ptr = mapped;
                current_.size = static_cast<size_t>(st.st_size);
                current_.fd = fd;
            } else {
                close(fd);
            }
        } else {
            close(fd);
        }
    }

    current_.stage_id = stage_id;
    current_.artifact_path = artifact_path;
    active_ = true;
}

int32_t ExclusiveScheduler::acquire_stage(const char* stage_id,
                                          const char* artifact_path,
                                          bool* out_reused) noexcept {
    if (!stage_id || !artifact_path || stage_id[0] == '\0') {
        return IZANAMI_ERR_INVALID_ARG;
    }
    std::lock_guard<std::mutex> lock(mutex_);
    if (active_ && current_.stage_id == stage_id && current_.artifact_path == artifact_path) {
        if (out_reused) *out_reused = true;
        return IZANAMI_OK;
    }

    if (out_reused) *out_reused = false;

    // Unwind currently mapped heavy artifact via MADV_DONTNEED before mapping the next stage.
    unmap_current_locked();
    map_artifact_locked(stage_id, artifact_path);
    return IZANAMI_OK;
}

void ExclusiveScheduler::release_current() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    unmap_current_locked();
}

void ExclusiveScheduler::set_default_home_model(const char* stage_id,
                                                const char* artifact_path,
                                                const char* mmproj_path) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!artifact_path || artifact_path[0] == '\0') {
        default_home_stage_id_.clear();
        default_home_model_.clear();
        default_home_mmproj_.clear();
        return;
    }
    default_home_stage_id_ = (stage_id && stage_id[0] != '\0') ? stage_id : "brain.local";
    default_home_model_ = artifact_path;
    default_home_mmproj_ = mmproj_path ? mmproj_path : "";
}

void ExclusiveScheduler::clear_default_home_model() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    default_home_stage_id_.clear();
    default_home_model_.clear();
    default_home_mmproj_.clear();
}

bool ExclusiveScheduler::has_default_home_model() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return !default_home_model_.empty();
}

std::string ExclusiveScheduler::default_home_model() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return default_home_model_;
}

std::string ExclusiveScheduler::default_home_mmproj() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return default_home_mmproj_;
}

int32_t ExclusiveScheduler::on_task_settled(bool* out_restored) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (out_restored) *out_restored = false;

    if (default_home_model_.empty()) {
        unmap_current_locked();
        return IZANAMI_OK;
    }

    // Hot-reuse if default_home_model is already mapped.
    if (active_ &&
        current_.stage_id == default_home_stage_id_ &&
        current_.artifact_path == default_home_model_) {
        return IZANAMI_OK;
    }

    // Unload specialized model cleanly via MADV_DONTNEED and restore default_home_model.
    unmap_current_locked();
    map_artifact_locked(default_home_stage_id_.c_str(), default_home_model_.c_str());
    if (out_restored) *out_restored = true;
    return IZANAMI_OK;
}

ExclusiveScheduler::ResourceGuard::ResourceGuard(ExclusiveScheduler& scheduler,
                                                 const char* specialized_stage_id,
                                                 const char* specialized_artifact_path) noexcept
    : scheduler_(scheduler) {
    if (scheduler_.acquire_stage(specialized_stage_id, specialized_artifact_path, &reused_) == IZANAMI_OK) {
        acquired_ = true;
    }
}

ExclusiveScheduler::ResourceGuard::~ResourceGuard() noexcept {
    settle();
}

void ExclusiveScheduler::ResourceGuard::settle() noexcept {
    if (settled_) return;
    settled_ = true;
    if (acquired_) {
        scheduler_.on_task_settled(nullptr);
    }
}

bool ExclusiveScheduler::is_busy() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return active_;
}

bool ExclusiveScheduler::is_stage_active(const char* stage_id) const noexcept {
    if (!stage_id) return false;
    std::lock_guard<std::mutex> lock(mutex_);
    return active_ && current_.stage_id == stage_id;
}

std::string ExclusiveScheduler::active_stage_id() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return current_.stage_id;
}

std::string ExclusiveScheduler::active_artifact_path() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return current_.artifact_path;
}

size_t ExclusiveScheduler::active_mapped_bytes() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return current_.size;
}

} // namespace izanami
