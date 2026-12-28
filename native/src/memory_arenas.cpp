#include "memory_arenas.hpp"

#include <chrono>
#include <cmath>
#include <cstring>
#include <fcntl.h>
#include <filesystem>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#if defined(__ARM_NEON)
#include <arm_neon.h>
#endif

namespace izanami {

namespace {
uint64_t now_epoch_ms() noexcept {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
}

uint64_t fnv1a_64(const char* data, size_t len, uint64_t seed) noexcept {
    uint64_t h = 14695981039346656037ULL ^ seed;
    for (size_t i = 0; i < len; ++i) {
        h ^= static_cast<uint8_t>(data[i]);
        h *= 1099511628211ULL;
    }
    return h;
}
} // namespace

SparseMmapArena::~SparseMmapArena() noexcept {
    close();
}

bool SparseMmapArena::open(const std::string& dir, const std::string& prefix, size_t max_bytes) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    close();

    std::error_code ec;
    std::filesystem::create_directories(dir, ec);
    dir_ = dir;
    prefix_ = prefix;
    data_cap_ = max_bytes;

    const std::string data_path = dir + "/" + prefix + ".mmap";
    const std::string idx_path = dir + "/" + prefix + ".idx";
    const std::string sim_path = dir + "/" + prefix + ".sim";
    const std::string emb_path = dir + "/" + prefix + ".emb";

    data_fd_ = ::open(data_path.c_str(), O_RDWR | O_CREAT, 0600);
    idx_fd_ = ::open(idx_path.c_str(), O_RDWR | O_CREAT, 0600);
    sim_fd_ = ::open(sim_path.c_str(), O_RDWR | O_CREAT, 0600);
    emb_fd_ = ::open(emb_path.c_str(), O_RDWR | O_CREAT, 0600);

    if (data_fd_ < 0) return false;
    if (ftruncate(data_fd_, static_cast<off_t>(data_cap_)) != 0) {
        close();
        return false;
    }
    void* mapped = mmap(nullptr, data_cap_, PROT_READ | PROT_WRITE, MAP_SHARED, data_fd_, 0);
    if (mapped == MAP_FAILED) {
        close();
        return false;
    }
    data_map_ = static_cast<uint8_t*>(mapped);
    data_cursor_ = 0;

    if (idx_fd_ >= 0) {
        struct stat st{};
        if (fstat(idx_fd_, &st) == 0 && st.st_size >= static_cast<off_t>(sizeof(PackedIndexEntry))) {
            const size_t count = static_cast<size_t>(st.st_size) / sizeof(PackedIndexEntry);
            index_entries_.resize(count);
            const ssize_t r = pread(idx_fd_, index_entries_.data(), count * sizeof(PackedIndexEntry), 0);
            if (r > 0 && !index_entries_.empty()) {
                const auto& last = index_entries_.back();
                data_cursor_ = last.offset + last.length;
            }
        }
    }
    if (sim_fd_ >= 0 && !index_entries_.empty()) {
        simhashes_.resize(index_entries_.size());
        pread(sim_fd_, simhashes_.data(), index_entries_.size() * sizeof(SimHash256), 0);
    }
    return true;
}

void SparseMmapArena::close() noexcept {
    if (data_map_ && data_cap_ > 0) {
        munmap(data_map_, data_cap_);
        data_map_ = nullptr;
        data_cap_ = 0;
    }
    if (data_fd_ >= 0) { ::close(data_fd_); data_fd_ = -1; }
    if (idx_fd_ >= 0) { ::close(idx_fd_); idx_fd_ = -1; }
    if (sim_fd_ >= 0) { ::close(sim_fd_); sim_fd_ = -1; }
    if (emb_fd_ >= 0) { ::close(emb_fd_); emb_fd_ = -1; }
    index_entries_.clear();
    simhashes_.clear();
    data_cursor_ = 0;
}

uint32_t SparseMmapArena::append(const std::string& payload, uint16_t flags, const float* embedding_384) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!data_map_ || payload.size() > data_cap_) return 0;

    if (data_cursor_ + payload.size() > data_cap_) {
        data_cursor_ = 0; // Ring wrap for scratchpad arena
    }

    std::memcpy(data_map_ + data_cursor_, payload.data(), payload.size());
    PackedIndexEntry entry{};
    entry.offset = data_cursor_;
    entry.length = static_cast<uint32_t>(payload.size());
    entry.id = static_cast<uint32_t>(index_entries_.size() + 1);
    entry.timestamp_ms = now_epoch_ms();
    entry.flags = flags;
    data_cursor_ += payload.size();

    const SimHash256 hash = compute_simhash(payload);
    index_entries_.push_back(entry);
    simhashes_.push_back(hash);

    if (idx_fd_ >= 0) {
        const off_t off = static_cast<off_t>((index_entries_.size() - 1) * sizeof(PackedIndexEntry));
        pwrite(idx_fd_, &entry, sizeof(entry), off);
    }
    if (sim_fd_ >= 0) {
        const off_t off = static_cast<off_t>((simhashes_.size() - 1) * sizeof(SimHash256));
        pwrite(sim_fd_, &hash, sizeof(hash), off);
    }
    if (emb_fd_ >= 0 && embedding_384) {
        const off_t off = static_cast<off_t>((index_entries_.size() - 1) * 384 * sizeof(float));
        pwrite(emb_fd_, embedding_384, 384 * sizeof(float), off);
    }
    return entry.id;
}

std::string SparseMmapArena::read_entry(size_t index) const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!data_map_ || index >= index_entries_.size()) return {};
    const auto& e = index_entries_[index];
    if (e.offset + e.length > data_cap_) return {};
    return std::string(reinterpret_cast<const char*>(data_map_ + e.offset), e.length);
}

bool SparseMmapArena::read_index(size_t index, PackedIndexEntry* out_entry) const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!out_entry || index >= index_entries_.size()) return false;
    *out_entry = index_entries_[index];
    return true;
}

bool SparseMmapArena::read_simhash(size_t index, SimHash256* out_hash) const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!out_hash || index >= simhashes_.size()) return false;
    *out_hash = simhashes_[index];
    return true;
}

bool SparseMmapArena::truncate_to(size_t entry_count) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (entry_count > index_entries_.size()) return false;
    index_entries_.resize(entry_count);
    simhashes_.resize(entry_count);
    data_cursor_ = index_entries_.empty() ? 0 : (index_entries_.back().offset + index_entries_.back().length);
    if (idx_fd_ >= 0) ftruncate(idx_fd_, static_cast<off_t>(entry_count * sizeof(PackedIndexEntry)));
    if (sim_fd_ >= 0) ftruncate(sim_fd_, static_cast<off_t>(entry_count * sizeof(SimHash256)));
    return true;
}

size_t SparseMmapArena::entry_count() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return index_entries_.size();
}

size_t SparseMmapArena::used_bytes() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return static_cast<size_t>(data_cursor_);
}

SimHash256 SparseMmapArena::compute_simhash(const std::string& text) noexcept {
    int32_t acc[256]{};
    size_t i = 0;
    while (i < text.size()) {
        while (i < text.size() && static_cast<unsigned char>(text[i]) <= ' ') ++i;
        const size_t start = i;
        while (i < text.size() && static_cast<unsigned char>(text[i]) > ' ') ++i;
        if (i == start) continue;

        const uint64_t h0 = fnv1a_64(text.data() + start, i - start, 0x11111111ULL);
        const uint64_t h1 = fnv1a_64(text.data() + start, i - start, 0x22222222ULL);
        const uint64_t h2 = fnv1a_64(text.data() + start, i - start, 0x33333333ULL);
        const uint64_t h3 = fnv1a_64(text.data() + start, i - start, 0x44444444ULL);
        const uint64_t hs[4] = {h0, h1, h2, h3};
        for (int w = 0; w < 4; ++w) {
            for (int b = 0; b < 64; ++b) {
                acc[w * 64 + b] += ((hs[w] >> b) & 1ULL) ? 1 : -1;
            }
        }
    }

    SimHash256 out{};
    for (int bit = 0; bit < 256; ++bit) {
        if (acc[bit] > 0) {
            out.bytes[bit >> 3] |= static_cast<uint8_t>(1u << (bit & 7));
        }
    }
    return out;
}

uint32_t SparseMmapArena::hamming_distance(const SimHash256& a, const SimHash256& b) noexcept {
#if defined(__ARM_NEON)
    uint8x16_t a0 = vld1q_u8(a.bytes);
    uint8x16_t b0 = vld1q_u8(b.bytes);
    uint8x16_t a1 = vld1q_u8(a.bytes + 16);
    uint8x16_t b1 = vld1q_u8(b.bytes + 16);
    uint8x16_t c0 = vcntq_u8(veorq_u8(a0, b0));
    uint8x16_t c1 = vcntq_u8(veorq_u8(a1, b1));
    return static_cast<uint32_t>(vaddvq_u8(c0) + vaddvq_u8(c1));
#else
    uint32_t dist = 0;
    for (size_t i = 0; i < 32; ++i) {
        dist += static_cast<uint32_t>(__builtin_popcount(static_cast<unsigned int>(a.bytes[i] ^ b.bytes[i])));
    }
    return dist;
#endif
}

float SparseMmapArena::cosine_similarity_384(const float* a, const float* b) noexcept {
    if (!a || !b) return 0.0f;
#if defined(__ARM_NEON)
    float32x4_t dot_v = vdupq_n_f32(0.0f);
    float32x4_t na_v = vdupq_n_f32(0.0f);
    float32x4_t nb_v = vdupq_n_f32(0.0f);
    for (size_t i = 0; i < 384; i += 4) {
        float32x4_t va = vld1q_f32(a + i);
        float32x4_t vb = vld1q_f32(b + i);
        dot_v = vfmaq_f32(dot_v, va, vb);
        na_v = vfmaq_f32(na_v, va, va);
        nb_v = vfmaq_f32(nb_v, vb, vb);
    }
    const float dot = vaddvq_f32(dot_v);
    const float denom = std::sqrt(vaddvq_f32(na_v)) * std::sqrt(vaddvq_f32(nb_v));
    return denom > 1e-6f ? dot / denom : 0.0f;
#else
    float dot = 0.0f, na = 0.0f, nb = 0.0f;
    for (size_t i = 0; i < 384; ++i) {
        dot += a[i] * b[i];
        na += a[i] * a[i];
        nb += b[i] * b[i];
    }
    const float denom = std::sqrt(na) * std::sqrt(nb);
    return denom > 1e-6f ? dot / denom : 0.0f;
#endif
}

bool MemoryArenas::init(const std::string& workspace_dir) noexcept {
    const std::string base = workspace_dir + "/arenas";
    const bool ok1 = gotchas.open(base + "/gotchas", "gotchas", 16ULL * 1024ULL * 1024ULL);
    const bool ok2 = longterm.open(base + "/longterm", "longterm", 64ULL * 1024ULL * 1024ULL);
    const bool ok3 = rag.open(base + "/rag", "rag", 128ULL * 1024ULL * 1024ULL);
    const bool ok4 = scratchpad.open(base + "/scratchpad", "scratchpad", 64ULL * 1024ULL * 1024ULL);
    const bool ok5 = assets.open(base + "/assets", "assets", 64ULL * 1024ULL * 1024ULL);
    const bool ok6 = history.open(base + "/history", "history", 64ULL * 1024ULL * 1024ULL);
    return ok1 && ok2 && ok3 && ok4 && ok5 && ok6;
}

void MemoryArenas::shutdown() noexcept {
    gotchas.close();
    longterm.close();
    rag.close();
    scratchpad.close();
    assets.close();
    history.close();
}

} // namespace izanami
