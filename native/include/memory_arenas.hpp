#pragma once
#include <array>
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

namespace izanami {

struct PackedIndexEntry {
    uint64_t offset;
    uint32_t length;
    uint32_t id;
    uint64_t timestamp_ms;
    uint16_t flags;
} __attribute__((packed));

static_assert(sizeof(PackedIndexEntry) == 26, "PackedIndexEntry must be 26 bytes");

struct SimHash256 {
    uint8_t bytes[32]{};
};

class SparseMmapArena {
public:
    SparseMmapArena() noexcept = default;
    ~SparseMmapArena() noexcept;

    SparseMmapArena(const SparseMmapArena&) = delete;
    SparseMmapArena& operator=(const SparseMmapArena&) = delete;

    bool open(const std::string& dir, const std::string& prefix, size_t max_bytes) noexcept;
    void close() noexcept;

    uint32_t append(const std::string& payload, uint16_t flags = 0, const float* embedding_384 = nullptr) noexcept;
    std::string read_entry(size_t index) const noexcept;
    bool read_index(size_t index, PackedIndexEntry* out_entry) const noexcept;
    bool read_simhash(size_t index, SimHash256* out_hash) const noexcept;
    bool truncate_to(size_t entry_count) noexcept;
    size_t entry_count() const noexcept;
    size_t used_bytes() const noexcept;

    static SimHash256 compute_simhash(const std::string& text) noexcept;
    static uint32_t hamming_distance(const SimHash256& a, const SimHash256& b) noexcept;
    static float cosine_similarity_384(const float* a, const float* b) noexcept;

private:
    mutable std::mutex mutex_;
    std::string dir_;
    std::string prefix_;
    int data_fd_ = -1;
    int idx_fd_ = -1;
    int sim_fd_ = -1;
    int emb_fd_ = -1;
    uint8_t* data_map_ = nullptr;
    size_t data_cap_ = 0;
    uint64_t data_cursor_ = 0;
    std::vector<PackedIndexEntry> index_entries_;
    std::vector<SimHash256> simhashes_;
};

class MemoryArenas {
public:
    bool init(const std::string& workspace_dir) noexcept;
    void shutdown() noexcept;

    SparseMmapArena gotchas;
    SparseMmapArena longterm;
    SparseMmapArena rag;
    SparseMmapArena scratchpad;
    SparseMmapArena assets;
    SparseMmapArena history;
};

} // namespace izanami
