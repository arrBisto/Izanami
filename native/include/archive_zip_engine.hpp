#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <string>

namespace izanami {

class ArchiveZipEngine {
public:
    explicit ArchiveZipEngine(SwarmScratchPad& scratchpad) noexcept;
    ~ArchiveZipEngine() noexcept = default;

    ArchiveZipEngine(const ArchiveZipEngine&) = delete;
    ArchiveZipEngine& operator=(const ArchiveZipEngine&) = delete;

    int32_t list_entries(const char* archive_path, char* out_json_buf, size_t buf_len) const noexcept;
    int32_t extract(const char* archive_path, const char* dest_dir, bool zero_copy_mmap) noexcept;
    int32_t compress(const char* source_dir_or_file, const char* out_zip_path, int32_t compression_level) noexcept;

    static bool is_safe_entry_name(const std::string& entry_name) noexcept;

private:
    SwarmScratchPad& scratchpad_;
};

} // namespace izanami
