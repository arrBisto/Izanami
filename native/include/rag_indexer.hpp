#pragma once
#include "memory_arenas.hpp"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct RagChunkMeta {
    uint32_t chunk_id = 0;
    std::string file_path;
    uint32_t start_offset = 0;
    SimHash256 hash{};
    std::string text;
};

class RagIndexer {
public:
    explicit RagIndexer(SparseMmapArena& arena) noexcept;

    int32_t index_folder(const char* folder_path, uint32_t* out_chunks_indexed) noexcept;
    int32_t query(const char* query_utf8, uint32_t top_k, char* out_json_buf, size_t buf_len) const noexcept;

private:
    static bool is_supported_extension(const std::string& ext) noexcept;

    SparseMmapArena& arena_;
    mutable std::mutex mutex_;
    std::vector<RagChunkMeta> chunks_;
    uint32_t next_chunk_id_ = 1;
};

} // namespace izanami
