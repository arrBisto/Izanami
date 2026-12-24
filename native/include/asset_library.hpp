#pragma once
#include "izanami_c_abi.h"
#include "memory_arenas.hpp"
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct AssetMetaRecord {
    uint32_t asset_id = 0;
    asset_category_t category = ASSET_CAT_ALL;
    uint64_t size_bytes = 0;
    std::string file_path;
    std::string file_name;
    std::string tags_csv;
    std::string origin;
    std::string description;
    SimHash256 hash{};
};

// Registered as assets.library inside Cordis-cpp.
// Uses SparseMmapArena (<workspace>/arenas/assets/) with packed 26B index + 32B NEON SimHash.
class AssetLibrary {
public:
    AssetLibrary(SparseMmapArena& arena, SwarmScratchPad& scratchpad) noexcept;
    ~AssetLibrary() noexcept = default;

    AssetLibrary(const AssetLibrary&) = delete;
    AssetLibrary& operator=(const AssetLibrary&) = delete;

    void set_navigate_callback(on_navigate_internal_fn cb) noexcept;

    int32_t scan_and_index(const char* root_folder, uint32_t* out_total_indexed) noexcept;
    int32_t query(asset_category_t category,
                  const char* search_query,
                  uint32_t top_k,
                  char* out_json_buf,
                  size_t buf_len) const noexcept;
    int32_t register_generated(asset_category_t category,
                               const char* file_path,
                               const char* tags_csv,
                               const char* description,
                               const char* origin_label = "Generated") noexcept;
    int32_t send_to_target(uint32_t asset_id, const char* target_tool) noexcept;

    static asset_category_t classify_extension(const std::string& ext_lower) noexcept;
    static constexpr const char* fiber_id() noexcept { return "assets.library"; }

private:
    static std::string json_escape(const std::string& s) noexcept;

    SparseMmapArena& arena_;
    SwarmScratchPad& scratchpad_;
    mutable std::mutex mutex_;
    on_navigate_internal_fn nav_cb_ = nullptr;
    std::vector<AssetMetaRecord> records_;
    uint32_t next_asset_id_ = 1;
};

} // namespace izanami
