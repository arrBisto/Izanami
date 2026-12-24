#include "rag_indexer.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <cctype>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <sstream>
#include <system_error>

namespace izanami {

namespace {
std::string escape_json(const std::string& s) noexcept {
    std::string out;
    for (char c : s) {
        if (c == '"' || c == '\\') { out.push_back('\\'); out.push_back(c); }
        else if (c == '\n') out += "\\n";
        else if (c == '\r') continue;
        else out.push_back(c);
    }
    return out;
}
} // namespace

RagIndexer::RagIndexer(SparseMmapArena& arena) noexcept : arena_(arena) {}

bool RagIndexer::is_supported_extension(const std::string& ext) noexcept {
    return ext == ".md" || ext == ".txt" || ext == ".cpp" || ext == ".hpp" ||
           ext == ".h" || ext == ".c" || ext == ".py" || ext == ".kt" ||
           ext == ".rs" || ext == ".json";
}

int32_t RagIndexer::index_folder(const char* folder_path, uint32_t* out_chunks_indexed) noexcept {
    if (!folder_path || folder_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    std::error_code ec;
    const std::filesystem::path root(folder_path);
    if (!std::filesystem::exists(root, ec) || !std::filesystem::is_directory(root, ec)) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    uint32_t indexed = 0;
    constexpr size_t kChunkChars = 1800; // ~512 tokens
    constexpr size_t kStrideChars = 1440; // 20% overlap

    std::lock_guard<std::mutex> lock(mutex_);
    for (std::filesystem::recursive_directory_iterator it(root, ec), end; !ec && it != end; it.increment(ec)) {
        std::error_code fec;
        if (!it->is_regular_file(fec)) continue;
        std::string ext = it->path().extension().string();
        for (char& c : ext) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
        if (!is_supported_extension(ext)) continue;

        std::ifstream ifs(it->path().string());
        if (!ifs) continue;
        std::ostringstream ss;
        ss << ifs.rdbuf();
        const std::string content = ss.str();
        if (content.empty()) continue;

        for (size_t off = 0; off < content.size(); off += kStrideChars) {
            const std::string chunk = content.substr(off, std::min(kChunkChars, content.size() - off));
            arena_.append(it->path().string() + "\n" + chunk, 3);
            RagChunkMeta meta;
            meta.chunk_id = next_chunk_id_++;
            meta.file_path = it->path().string();
            meta.start_offset = static_cast<uint32_t>(off);
            meta.hash = SparseMmapArena::compute_simhash(chunk);
            meta.text = chunk.substr(0, std::min<size_t>(320, chunk.size()));
            chunks_.push_back(std::move(meta));
            ++indexed;
            if (off + kChunkChars >= content.size()) break;
        }
    }

    if (out_chunks_indexed) *out_chunks_indexed = indexed;
    return IZANAMI_OK;
}

int32_t RagIndexer::query(const char* query_utf8,
                          uint32_t top_k,
                          char* out_json_buf,
                          size_t buf_len) const noexcept {
    if (!query_utf8 || !out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    const SimHash256 qhash = SparseMmapArena::compute_simhash(query_utf8);

    std::lock_guard<std::mutex> lock(mutex_);
    std::vector<std::pair<uint32_t, size_t>> scored;
    scored.reserve(chunks_.size());
    for (size_t i = 0; i < chunks_.size(); ++i) {
        const uint32_t dist = SparseMmapArena::hamming_distance(qhash, chunks_[i].hash);
        scored.push_back({dist, i});
    }
    std::sort(scored.begin(), scored.end(), [](const auto& a, const auto& b) { return a.first < b.first; });

    const size_t limit = std::min<size_t>(std::max<uint32_t>(1, top_k), scored.size());
    std::string json = "[";
    for (size_t i = 0; i < limit; ++i) {
        if (i > 0) json.push_back(',');
        const auto& c = chunks_[scored[i].second];
        const float score = std::max(0.0f, 1.0f - (static_cast<float>(scored[i].first) / 256.0f));
        char num[96];
        std::snprintf(num, sizeof(num), "%u,\"offset\":%u,\"score\":%.3f",
                      c.chunk_id, c.start_offset, score);
        json += "{\"chunk_id\":" + std::string(num) +
                ",\"file_path\":\"" + escape_json(c.file_path) +
                "\",\"snippet\":\"" + escape_json(c.text) + "\"}";
    }
    json.push_back(']');

    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), n);
    out_json_buf[n] = '\0';
    return IZANAMI_OK;
}

} // namespace izanami
