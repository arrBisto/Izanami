#include "model_scanner.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <cctype>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <system_error>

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

bool is_token_boundary(char c) noexcept {
    return !std::isalnum(static_cast<unsigned char>(c));
}

bool contains_bounded_token(const std::string& s, const char* token) noexcept {
    const size_t tlen = std::strlen(token);
    if (tlen == 0 || s.size() < tlen) return false;
    size_t pos = 0;
    while ((pos = s.find(token, pos)) != std::string::npos) {
        const bool left_ok = (pos == 0) || is_token_boundary(s[pos - 1]);
        const bool right_ok = (pos + tlen == s.size()) || is_token_boundary(s[pos + tlen]);
        if (left_ok && right_ok) return true;
        pos += 1;
    }
    return false;
}

std::string strip_mmproj_key(const std::string& lower_name) noexcept {
    std::string k = lower_name;
    if (k.rfind("mmproj-", 0) == 0) k = k.substr(7);
    if (k.rfind("mmproj_", 0) == 0) k = k.substr(7);
    const size_t dot = k.rfind('.');
    if (dot != std::string::npos) k = k.substr(0, dot);
    return k;
}

std::string strip_quant_or_precision_suffix(std::string s) noexcept {
    static const char* kSuffixes[] = {
        "-q4_k_m", "-q4_k_s", "-q4_k", "-q4_0", "-q4_1", "-q5_k_m", "-q5_k_s",
        "-q6_k", "-q8_0", "-bf16", "-fp16", "-f16", "-fp32", "-f32",
        "_q4_k_m", "_q4_k_s", "_q4_0", "_q4_1", "_q8_0", "_bf16", "_fp16", "_f16"
    };
    for (const char* suf : kSuffixes) {
        const size_t len = std::strlen(suf);
        if (s.size() > len && s.compare(s.size() - len, len, suf) == 0) {
            s.resize(s.size() - len);
            break;
        }
    }
    return s;
}

struct MmprojEntry {
    std::string family;
    std::string param_size;
    std::string stem;
    std::string full_path;
};

bool is_auxiliary_role(const std::string& role) noexcept {
    return role == "embedder" || role == "tts" || role == "stt_vad" || role == "image_gen";
}
} // namespace

std::string ModelScanner::extract_param_size(const std::string& lower_name) noexcept {
    const std::string k = strip_mmproj_key(lower_name);
    // Check specific compound tokens first so "e4b" never collides with "4b".
    static const char* kSizes[] = {
        "e4b", "e2b",
        "0.5b", "0.6b", "1.5b", "1.7b", "2.5b", "3.8b",
        "72b", "70b", "32b", "27b", "24b", "14b", "12b",
        "9b", "8b", "7b", "4b", "3b", "2b", "1b"
    };
    for (const char* sz : kSizes) {
        if (contains_bounded_token(k, sz)) {
            return std::string(sz);
        }
    }
    return "";
}

std::string ModelScanner::extract_family_key(const std::string& lower_name) noexcept {
    std::string k = strip_mmproj_key(lower_name);
    // Normalize separators for consistent family comparison.
    for (char& c : k) {
        if (c == '_') c = '-';
    }
    if (k.rfind("gemma-4", 0) == 0) return "gemma-4";
    if (k.rfind("qwen3.5", 0) == 0) return "qwen3.5";
    if (k.rfind("qwen2.5-coder", 0) == 0) return "qwen2.5-coder";
    if (k.rfind("qwen2.5", 0) == 0) return "qwen2.5";

    const std::string sz = extract_param_size(lower_name);
    if (!sz.empty()) {
        const size_t pos = k.find(sz);
        if (pos != std::string::npos && pos > 0) {
            std::string prefix = k.substr(0, pos);
            while (!prefix.empty() && (prefix.back() == '-' || prefix.back() == '.')) {
                prefix.pop_back();
            }
            if (!prefix.empty()) return prefix;
        }
    }
    return strip_quant_or_precision_suffix(k);
}

std::string ModelScanner::classify_role(const std::string& lower_name, uint64_t size_bytes) noexcept {
    if (lower_name.find("stable-diffusion") != std::string::npos ||
        lower_name.find("anything-v5") != std::string::npos ||
        lower_name.find("sd-v1") != std::string::npos) {
        return "image_gen";
    }
    if (lower_name.find("kokoro") != std::string::npos ||
        lower_name.find("af_sarah") != std::string::npos ||
        lower_name.find("tts") != std::string::npos) {
        return "tts";
    }
    if ((lower_name.find("model_q4") != std::string::npos && lower_name.find(".onnx") != std::string::npos) ||
        lower_name.find("silero") != std::string::npos ||
        lower_name.find("vad") != std::string::npos ||
        lower_name.find("whisper") != std::string::npos ||
        lower_name.find("stt") != std::string::npos) {
        return "stt_vad";
    }
    if (lower_name.find("all-minilm") != std::string::npos ||
        lower_name.find("minilm") != std::string::npos ||
        lower_name.find("bge") != std::string::npos ||
        lower_name.find("embed") != std::string::npos) {
        return "embedder";
    }
    if (lower_name.find("coder") != std::string::npos || lower_name.find("codestral") != std::string::npos) {
        return "coder";
    }
    if (lower_name.find("qwen2.5-0.5b") != std::string::npos ||
        lower_name.find("draft") != std::string::npos ||
        lower_name.find("0.5b") != std::string::npos ||
        lower_name.find("0.6b") != std::string::npos) {
        return "draft";
    }
    if (lower_name.find("vl") != std::string::npos ||
        lower_name.find("qwen3.5") != std::string::npos ||
        lower_name.find("gemma-4") != std::string::npos ||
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

    std::vector<MmprojEntry> mmproj_entries;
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
            MmprojEntry entry;
            entry.family = extract_family_key(lower);
            entry.param_size = extract_param_size(lower);
            entry.stem = strip_quant_or_precision_suffix(strip_mmproj_key(lower));
            entry.full_path = it->path().string();
            mmproj_entries.push_back(std::move(entry));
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
        if (!is_auxiliary_role(desc.role)) {
            const std::string lower_base = to_lower_copy(desc.file_name);
            const std::string base_family = extract_family_key(lower_base);
            const std::string base_size = extract_param_size(lower_base);
            const std::string base_stem = strip_quant_or_precision_suffix(strip_mmproj_key(lower_base));

            for (const auto& mm : mmproj_entries) {
                const bool exact_stem_match = (!base_stem.empty() && base_stem == mm.stem);
                const bool strict_family_and_size_match =
                    (!base_size.empty() && base_size == mm.param_size &&
                     !base_family.empty() && base_family == mm.family);

                if (exact_stem_match || strict_family_and_size_match) {
                    desc.mmproj_path = mm.full_path;
                    if (desc.role == "unknown") desc.role = "primary_vlm";
                    break;
                }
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
