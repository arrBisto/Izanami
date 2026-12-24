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

    // Unwind currently mapped heavy artifact before mapping the next stage.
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
    return IZANAMI_OK;
}

void ExclusiveScheduler::release_current() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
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
