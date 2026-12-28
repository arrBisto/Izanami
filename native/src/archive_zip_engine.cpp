#include "archive_zip_engine.hpp"

#include <algorithm>
#include <cstring>
#include <filesystem>
#include <fstream>
#define MINIZ_NO_ZLIB_COMPATIBLE_NAMES
#include <miniz.h>
#include <string>

#if defined(__linux__) || defined(__ANDROID__)
#include <fcntl.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
#endif

namespace izanami {

namespace {

constexpr mz_uint kMaxArchiveEntries = 16384U;
constexpr mz_uint64 kMaxTotalExtractBytes = 2ULL * 1024ULL * 1024ULL * 1024ULL; // 2 GB cap

std::string json_escape(const std::string& input) noexcept {
    std::string out;
    out.reserve(input.size() + 8);
    for (char c : input) {
        switch (c) {
            case '\"': out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\n': out += "\\n"; break;
            case '\r': out += "\\r"; break;
            case '\t': out += "\\t"; break;
            default:
                if (static_cast<unsigned char>(c) >= 0x20) out.push_back(c);
                break;
        }
    }
    return out;
}

int32_t write_cstr(const std::string& src, char* dst, size_t dst_len) noexcept {
    if (!dst || dst_len == 0) return IZANAMI_ERR_INVALID_ARG;
    const size_t n = std::min(src.size(), dst_len - 1);
    if (n > 0) std::memcpy(dst, src.data(), n);
    dst[n] = '\0';
    return IZANAMI_OK;
}

struct ScopedMmap {
    void* ptr = nullptr;
    size_t size = 0;
#if defined(__linux__) || defined(__ANDROID__)
    int fd = -1;
#endif
    bool open_ro(const char* path) noexcept {
#if defined(__linux__) || defined(__ANDROID__)
        fd = ::open(path, O_RDONLY);
        if (fd < 0) return false;
        struct stat st{};
        if (::fstat(fd, &st) != 0 || st.st_size <= 0) {
            ::close(fd);
            fd = -1;
            return false;
        }
        size = static_cast<size_t>(st.st_size);
        void* mapped = ::mmap(nullptr, size, PROT_READ, MAP_PRIVATE, fd, 0);
        if (mapped == MAP_FAILED) {
            ::close(fd);
            fd = -1;
            size = 0;
            return false;
        }
        ::madvise(mapped, size, MADV_SEQUENTIAL);
        ptr = mapped;
        return true;
#else
        (void)path;
        return false;
#endif
    }
    ~ScopedMmap() noexcept {
#if defined(__linux__) || defined(__ANDROID__)
        if (ptr && size > 0) ::munmap(ptr, size);
        if (fd >= 0) ::close(fd);
#endif
    }
};

} // namespace

ArchiveZipEngine::ArchiveZipEngine(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

bool ArchiveZipEngine::is_safe_entry_name(const std::string& entry_name) noexcept {
    if (entry_name.empty()) return false;
    if (entry_name[0] == '/' || entry_name[0] == '\\') return false;
    if (entry_name.find("..") != std::string::npos) return false;
    if (entry_name.find(':') != std::string::npos) return false;
    if (entry_name.find('\0') != std::string::npos) return false;
    return true;
}

int32_t ArchiveZipEngine::list_entries(const char* archive_path, char* out_json_buf, size_t buf_len) const noexcept {
    if (!archive_path || archive_path[0] == '\0' || !out_json_buf || buf_len == 0) {
        return IZANAMI_ERR_INVALID_ARG;
    }
    if (std::string(archive_path).find("..") != std::string::npos) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    ScopedMmap map;
    mz_zip_archive zip{};
    mz_bool ok = MZ_FALSE;
    if (map.open_ro(archive_path)) {
        ok = mz_zip_reader_init_mem(&zip, map.ptr, map.size, 0);
    } else {
        ok = mz_zip_reader_init_file(&zip, archive_path, 0);
    }
    if (!ok) {
        return IZANAMI_ERR_MMAP_FAILED;
    }

    const mz_uint count = std::min(mz_zip_reader_get_num_files(&zip), kMaxArchiveEntries);
    std::string json = "{\"count\":";
    json += std::to_string(count);
    json += ",\"entries\":[";

    bool first = true;
    for (mz_uint i = 0; i < count; ++i) {
        mz_zip_archive_file_stat st{};
        if (!mz_zip_reader_file_stat(&zip, i, &st)) continue;
        if (!first) json += ",";
        first = false;
        json += "{\"name\":\"";
        json += json_escape(st.m_filename);
        json += "\",\"size\":";
        json += std::to_string(st.m_uncomp_size);
        json += ",\"compressed\":";
        json += std::to_string(st.m_comp_size);
        json += ",\"is_dir\":";
        json += (mz_zip_reader_is_file_a_directory(&zip, i) ? "true" : "false");
        json += "}";
        if (json.size() + 256 >= buf_len) break;
    }
    json += "]}";
    mz_zip_reader_end(&zip);
    return write_cstr(json, out_json_buf, buf_len);
}

int32_t ArchiveZipEngine::extract(const char* archive_path, const char* dest_dir, bool zero_copy_mmap) noexcept {
    if (!archive_path || !dest_dir || archive_path[0] == '\0' || dest_dir[0] == '\0') {
        return IZANAMI_ERR_INVALID_ARG;
    }

    std::error_code ec;
    const auto canonical_dest = std::filesystem::weakly_canonical(dest_dir, ec);
    if (ec) return IZANAMI_ERR_INVALID_ARG;
    std::filesystem::create_directories(canonical_dest, ec);
    const std::string root_str = canonical_dest.string();

    ScopedMmap map;
    mz_zip_archive zip{};
    mz_bool ok = MZ_FALSE;
    if (zero_copy_mmap && map.open_ro(archive_path)) {
        ok = mz_zip_reader_init_mem(&zip, map.ptr, map.size, 0);
    } else {
        ok = mz_zip_reader_init_file(&zip, archive_path, 0);
    }
    if (!ok) {
        return IZANAMI_ERR_MMAP_FAILED;
    }

    const mz_uint count = std::min(mz_zip_reader_get_num_files(&zip), kMaxArchiveEntries);
    mz_uint64 extracted_total = 0;
    mz_uint extracted_files = 0;

    for (mz_uint i = 0; i < count; ++i) {
        mz_zip_archive_file_stat st{};
        if (!mz_zip_reader_file_stat(&zip, i, &st)) continue;
        const std::string entry_name(st.m_filename);
        if (!is_safe_entry_name(entry_name)) continue;

        const auto target_path = std::filesystem::weakly_canonical(canonical_dest / entry_name, ec);
        if (ec) continue;
        const std::string target_str = target_path.string();
        if (target_str.rfind(root_str, 0) != 0) continue; // Block zip-slip

        if (mz_zip_reader_is_file_a_directory(&zip, i)) {
            std::filesystem::create_directories(target_path, ec);
            continue;
        }
        if (extracted_total + st.m_uncomp_size > kMaxTotalExtractBytes) {
            break; // Guard against decompression bombs
        }
        std::filesystem::create_directories(target_path.parent_path(), ec);
        if (mz_zip_reader_extract_to_file(&zip, i, target_str.c_str(), 0)) {
            extracted_total += st.m_uncomp_size;
            ++extracted_files;
        }
    }

    mz_zip_reader_end(&zip);
    scratchpad_.post("proot", "archive.unzip", ("Extracted " + std::to_string(extracted_files) + " files safely.").c_str());
    return IZANAMI_OK;
}

int32_t ArchiveZipEngine::compress(const char* source_dir_or_file, const char* out_zip_path, int32_t compression_level) noexcept {
    if (!source_dir_or_file || !out_zip_path || source_dir_or_file[0] == '\0' || out_zip_path[0] == '\0') {
        return IZANAMI_ERR_INVALID_ARG;
    }
    if (std::string(out_zip_path).find("..") != std::string::npos) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    const int level = std::clamp<int>(compression_level, 0, 9);
    std::error_code ec;
    const std::filesystem::path src(source_dir_or_file);
    if (!std::filesystem::exists(src, ec)) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    const std::filesystem::path out_p(out_zip_path);
    if (!out_p.parent_path().empty()) {
        std::filesystem::create_directories(out_p.parent_path(), ec);
    }

    mz_zip_archive zip{};
    if (!mz_zip_writer_init_file(&zip, out_zip_path, 0)) {
        return IZANAMI_ERR_INTERNAL;
    }

    mz_uint added = 0;
    if (std::filesystem::is_regular_file(src, ec)) {
        const std::string name = src.filename().string();
        if (mz_zip_writer_add_file(&zip, name.c_str(), src.string().c_str(), nullptr, 0, static_cast<mz_uint>(level))) {
            added = 1;
        }
    } else if (std::filesystem::is_directory(src, ec)) {
        std::filesystem::recursive_directory_iterator it(src, std::filesystem::directory_options::skip_permission_denied, ec);
        std::filesystem::recursive_directory_iterator end;
        for (; it != end && added < kMaxArchiveEntries; it.increment(ec)) {
            if (ec) { ec.clear(); continue; }
            if (!it->is_regular_file(ec)) continue;
            const auto rel = std::filesystem::relative(it->path(), src, ec);
            if (ec) { ec.clear(); continue; }
            const std::string entry = rel.generic_string();
            if (!is_safe_entry_name(entry)) continue;
            if (mz_zip_writer_add_file(&zip, entry.c_str(), it->path().string().c_str(), nullptr, 0, static_cast<mz_uint>(level))) {
                ++added;
            }
        }
    }

    const mz_bool finalized = mz_zip_writer_finalize_archive(&zip);
    mz_zip_writer_end(&zip);
    if (!finalized) return IZANAMI_ERR_INTERNAL;

    scratchpad_.post("proot", "archive.zip", ("Compressed " + std::to_string(added) + " entries -> " + out_p.filename().string()).c_str());
    return IZANAMI_OK;
}

} // namespace izanami
