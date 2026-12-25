#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <cstdint>

namespace izanami {

class ProceduralMediaDsp {
public:
    explicit ProceduralMediaDsp(SwarmScratchPad& scratchpad) noexcept;
    ~ProceduralMediaDsp() noexcept = default;

    ProceduralMediaDsp(const ProceduralMediaDsp&) = delete;
    ProceduralMediaDsp& operator=(const ProceduralMediaDsp&) = delete;

    int32_t generate_sfx_wav(sfx_preset_t preset,
                             float pitch_hz,
                             float duration_sec,
                             uint32_t seed,
                             const char* out_wav_path) noexcept;

    int32_t generate_pbr_maps(const char* albedo_png_path,
                              const char* out_normal_png,
                              const char* out_roughness_png,
                              float bump_strength) noexcept;

private:
    SwarmScratchPad& scratchpad_;
};

} // namespace izanami
