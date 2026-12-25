#pragma once
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace izanami {

struct ModelDescriptor {
    std::string file_name;
    std::string full_path;
    std::string mmproj_path;
    std::string role; // primary_vlm, heavy_vlm, coder, draft, embedder, tts, stt_vad, image_gen, unknown
    uint64_t size_bytes = 0;
};

class ModelScanner {
public:
    static std::vector<ModelDescriptor> scan_folder(const char* folder_path) noexcept;
    static int32_t scan_folder_to_json(const char* folder_path, char* out_json_buf, size_t buf_len) noexcept;
    static std::string classify_role(const std::string& lower_name, uint64_t size_bytes) noexcept;
    static std::string extract_param_size(const std::string& lower_name) noexcept;
    static std::string extract_family_key(const std::string& lower_name) noexcept;
};

} // namespace izanami
