#pragma once
#include "brain_local.hpp"
#include "exclusive_scheduler.hpp"
#include "izanami_c_abi.h"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>

namespace izanami {

// LIFO RAII guard that guarantees exclusive_stage release and weight unmapping on every exit path.
class ImageGenResourceGuard {
public:
    explicit ImageGenResourceGuard(ExclusiveScheduler& scheduler) noexcept
        : scheduler_(scheduler), active_(true) {}
    ~ImageGenResourceGuard() noexcept { release(); }

    ImageGenResourceGuard(const ImageGenResourceGuard&) = delete;
    ImageGenResourceGuard& operator=(const ImageGenResourceGuard&) = delete;

    void release() noexcept {
        if (active_) {
            scheduler_.release_current();
            active_ = false;
        }
    }

private:
    ExclusiveScheduler& scheduler_;
    bool active_ = false;
};

// Registered as media.image_gen inside root->isolate("exclusive_stage").
class ImageGenPlugin {
public:
    ImageGenPlugin(ExclusiveScheduler& scheduler, BrainLocal& brain_local) noexcept;
    ~ImageGenPlugin() noexcept = default;

    ImageGenPlugin(const ImageGenPlugin&) = delete;
    ImageGenPlugin& operator=(const ImageGenPlugin&) = delete;

    void set_models_dir(const std::string& dir) noexcept;
    int32_t generate_offline(const image_gen_request_pod_t& req) noexcept;

    static constexpr const char* fiber_id() noexcept { return "media.image_gen"; }
    static constexpr const char* stage_id() noexcept { return "exclusive_stage"; }

private:
    static bool write_minimal_png_rgba(const char* path,
                                       const uint8_t* rgba,
                                       int32_t width,
                                       int32_t height) noexcept;

    ExclusiveScheduler& scheduler_;
    BrainLocal& brain_local_;
    mutable std::mutex mutex_;
    std::string models_dir_;
};

} // namespace izanami
