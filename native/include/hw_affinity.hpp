#pragma once
#include <cstdint>
#include <cstdlib>
#include <string>

#if defined(__linux__) || defined(__ANDROID__)
#include <sched.h>
#include <sys/mman.h>
#include <unistd.h>
#endif

namespace izanami {

enum class CoreCluster : uint8_t {
    EFFICIENCY_A55 = 0, // CPU 0, 1, 2, 3 (4x Cortex-A55)
    PERFORMANCE_X1 = 1  // CPU 4, 5, 6, 7 (3x Cortex-A78 + 1x Cortex-X1)
};

inline bool pin_current_thread(CoreCluster cluster) noexcept {
#if defined(__linux__) || defined(__ANDROID__)
    cpu_set_t cpuset;
    CPU_ZERO(&cpuset);
    if (cluster == CoreCluster::PERFORMANCE_X1) {
        CPU_SET(4, &cpuset);
        CPU_SET(5, &cpuset);
        CPU_SET(6, &cpuset);
        CPU_SET(7, &cpuset);
    } else {
        CPU_SET(0, &cpuset);
        CPU_SET(1, &cpuset);
        CPU_SET(2, &cpuset);
        CPU_SET(3, &cpuset);
    }
    return sched_setaffinity(0, sizeof(cpu_set_t), &cpuset) == 0;
#else
    (void)cluster;
    return true;
#endif
}

inline bool configure_vulkan_shader_cache(const char* cache_dir) noexcept {
    if (!cache_dir || cache_dir[0] == '\0') {
        return false;
    }
#if defined(__linux__) || defined(__ANDROID__)
    return setenv("GGML_VK_CACHE_DIR", cache_dir, 1) == 0;
#else
    return true;
#endif
}

inline bool prewarm_mmap_region(void* addr, size_t len) noexcept {
    if (!addr || len == 0) {
        return false;
    }
#if defined(__linux__) || defined(__ANDROID__)
    return madvise(addr, len, MADV_WILLNEED) == 0;
#else
    return true;
#endif
}

} // namespace izanami
