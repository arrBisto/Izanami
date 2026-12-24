#include "model_scanner.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <cctype>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <system_error>
#include <unordered_map>

namespace izanami {

namespace {
std::string to_lower_copy(const std::string& s) noexcept {
    std::string out = s;
    for (char& c : out) {
        c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    }
    return out;
}

std::string json_escape(const std::string& s) noexcept {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        if (c == '"' || c == '\\') {
            out.push_back('\\');
            out.push_back(c);
        } else if (c == '\n') {
            out += "\\n";
        } else if (c == '\r') {
            out += "\\r";
        } else if (c == '\t') {
            out += "\\t";
        } else {
            out.push_back(c);
        }
    }
    return out;
}

std::string strip_mmproj_key(const std::string& lower_name) noexcept {
    std::string k = lower_name;
    if (k.rfind("mmproj-", 0) == 0) k = k.substr(7);
    if (k.rfind("mmproj_", 0) == 0) k = k.substr(7);
    const size_t dot = k.rfind('.');
    if (dot != std::string::npos) k = k.substr(0, dot);
    return k;
}
} // namespace

std::string ModelScanner::classify_role(const std::string& lower_name, uint64_t size_bytes) noexcept {
    if (lower_name.find("stable-diffusion") != std::string::npos ||
        lower_name.find("anything-v5") != std::string::npos ||
        lower_name.find("sd-v1") != std::string::npos) {
        return "image_gen";
    }
    if (lower_name.find("kokoro") != std::string::npos || lower_name.find("tts") != std::string::npos) {
        return "tts";
    }
    if (lower_name.find("whisper") != std::string::npos || lower_name.find("vad") != std::string::npos ||
        lower_name.find("stt") != std::string::npos || lower_name.find("silero") != std::string::npos ||
        (lower_name.find("model_q4") != std::string::npos && lower_name.find(".onnx") != std::string::npos)) {
        return "stt";
    }
    if (lower_name.find("minilm") != std::string::npos || lower_name.find("bge") != std::string::npos ||
        lower_name.find("embed") != std::string::npos) {
        return "embedder";
    }
    if (lower_name.find("coder") != std::string::npos || lower_name.find("codestral") != std::string::npos) {
        return "coder";
    }
    if (lower_name.find("draft") != std::string::npos || lower_name.find("0.5b") != std::string::npos ||
        lower_name.find("0.6b") != std::string::npos) {
        return "draft";
    }
    if (lower_name.find("vl") != std::string::npos || lower_name.find("qwen3.5") != std::string::npos ||
        lower_name.find("vision") != std::string::npos) {
        return size_bytes > (4ULL * 1024ULL * 1024ULL * 1024ULL) ? "heavy_vlm" : "primary_vlm";
    }
    if (lower_name.find(".gguf") != std::string::npos) {
        return size_bytes > (4ULL * 1024ULL * 1024ULL * 1024ULL) ? "heavy_vlm" : "primary_vlm";
    }
    return "unknown";
}

std::vector<ModelDescriptor> ModelScanner::scan_folder(const char* folder_path) noexcept {
    std::vector<ModelDescriptor> models;
    if (!folder_path || folder_path[0] == '\0') return models;

    std::error_code ec;
    const std::filesystem::path root(folder_path);
    if (!std::filesystem::exists(root, ec) || !std::filesystem::is_directory(root, ec)) {
        return models;
    }

    std::unordered_map<std::string, std::string> mmproj_map;
    std::vector<ModelDescriptor> raw;

    for (std::filesystem::directory_iterator it(root, ec), end; !ec && it != end; it.increment(ec)) {
        std::error_code file_ec;
        if (!it->is_regular_file(file_ec)) continue;
        const auto ext = to_lower_copy(it->path().extension().string());
        if (ext != ".gguf" && ext != ".onnx" && ext != ".bin") continue;

        const std::string fname = it->path().filename().string();
        const std::string lower = to_lower_copy(fname);
        const uint64_t fsize = static_cast<uint64_t>(it->file_size(file_ec));

        if (lower.rfind("mmproj", 0) == 0 && ext == ".gguf") {
            mmproj_map[strip_mmproj_key(lower)] = it->path().string();
            continue;
        }

        ModelDescriptor desc;
        desc.file_name = fname;
        desc.full_path = it->path().string();
        desc.size_bytes = fsize;
        desc.role = classify_role(lower, fsize);
        raw.push_back(std::move(desc));
    }

    for (auto& desc : raw) {
        const std::string lower_base = to_lower_copy(desc.file_name);
        for (const auto& kv : mmproj_map) {
            const std::string prefix = kv.first.substr(0, std::min<size_t>(kv.first.size(), 8));
            if (!prefix.empty() && lower_base.find(prefix) != std::string::npos) {
                desc.mmproj_path = kv.second;
                if (desc.role == "unknown") desc.role = "primary_vlm";
                break;
            }
        }
        models.push_back(std::move(desc));
    }

    std::sort(models.begin(), models.end(), [](const ModelDescriptor& a, const ModelDescriptor& b) {
        return a.file_name < b.file_name;
    });
    return models;
}

int32_t ModelScanner::scan_folder_to_json(const char* folder_path, char* out_json_buf, size_t buf_len) noexcept {
    if (!out_json_buf || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    const auto models = scan_folder(folder_path);

    std::string json = "[";
    for (size_t i = 0; i < models.size(); ++i) {
        if (i > 0) json.push_back(',');
        char size_buf[32];
        std::snprintf(size_buf, sizeof(size_buf), "%llu",
                      static_cast<unsigned long long>(models[i].size_bytes));
        json += "{\"name\":\"" + json_escape(models[i].file_name) +
                "\",\"path\":\"" + json_escape(models[i].full_path) +
                "\",\"mmproj\":\"" + json_escape(models[i].mmproj_path) +
                "\",\"role\":\"" + json_escape(models[i].role) +
                "\",\"size_bytes\":" + size_buf + "}";
    }
    json.push_back(']');

    const size_t copy_len = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_buf, json.data(), copy_len);
    out_json_buf[copy_len] = '\0';
    return IZANAMI_OK;
}

} // namespace izanami
