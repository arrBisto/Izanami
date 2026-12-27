#include "asset_library.hpp"

#include <algorithm>
#include <cctype>
#include <cstring>
#include <filesystem>
#include <utility>

namespace izanami {

namespace {
std::string lower_ext(const std::filesystem::path& p) noexcept {
    std::string ext = p.extension().string();
    for (char& c : ext) {
        c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    }
    return ext;
}

int32_t copy_json(const std::string& src, char* dst, size_t len) noexcept {
    if (!dst || len == 0) return IZANAMI_ERR_INVALID_ARG;
    const size_t n = std::min(src.size(), len - 1);
    if (n > 0) std::memcpy(dst, src.data(), n);
    dst[n] = '\0';
    return IZANAMI_OK;
}
} // namespace

AssetLibrary::AssetLibrary(SparseMmapArena& arena, SwarmScratchPad& scratchpad) noexcept
    : arena_(arena), scratchpad_(scratchpad) {}

void AssetLibrary::set_navigate_callback(on_navigate_internal_fn cb) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    nav_cb_ = cb;
}

std::string AssetLibrary::json_escape(const std::string& s) noexcept {
    std::string out;
    out.reserve(s.size() + 8);
    for (char c : s) {
        if (c == '\\') out += "\\\\";
        else if (c == '"') out += "\\\"";
        else if (c == '\n') out += "\\n";
        else if (c == '\r') out += "\\r";
        else out.push_back(c);
    }
    return out;
}

asset_category_t AssetLibrary::classify_extension(const std::string& ext_lower) noexcept {
    if (ext_lower == ".vrm") return ASSET_CAT_CHARACTERS_VRM;
    if (ext_lower == ".tscn" || ext_lower == ".blend" || ext_lower == ".hdr" || ext_lower == ".exr") {
        return ASSET_CAT_WORLD_ENV;
    }
    if (ext_lower == ".png" || ext_lower == ".webp" || ext_lower == ".jpg" || ext_lower == ".jpeg") {
        return ASSET_CAT_SPRITES_2D_25D;
    }
    if (ext_lower == ".glb" || ext_lower == ".gltf" || ext_lower == ".fbx" ||
        ext_lower == ".obj" || ext_lower == ".stl") {
        return ASSET_CAT_MODELS_3D;
    }
    if (ext_lower == ".ktx2" || ext_lower == ".tga" || ext_lower == ".dds" || ext_lower == ".tres") {
        return ASSET_CAT_TEXTURES_MATS;
    }
    if (ext_lower == ".glsl" || ext_lower == ".gdshader" || ext_lower == ".spv" || ext_lower == ".shader") {
        return ASSET_CAT_VFX_SHADERS;
    }
    if (ext_lower == ".wav" || ext_lower == ".ogg" || ext_lower == ".mp3" || ext_lower == ".flac") {
        return ASSET_CAT_SFX_AUDIO;
    }
    return ASSET_CAT_ALL;
}

int32_t AssetLibrary::scan_and_index(const char* root_folder, uint32_t* out_total_indexed) noexcept {
    if (!root_folder || root_folder[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    std::error_code ec;
    const std::filesystem::path root(root_folder);
    if (!std::filesystem::exists(root, ec) || !std::filesystem::is_directory(root, ec)) {
        if (out_total_indexed) *out_total_indexed = 0;
        return IZANAMI_ERR_INVALID_ARG;
    }

    uint32_t count = 0;
    for (std::filesystem::recursive_directory_iterator it(root, std::filesystem::directory_options::skip_permission_denied, ec), end;
         it != end && !ec; it.increment(ec)) {
        if (!it->is_regular_file(ec)) continue;
        const std::string ext = lower_ext(it->path());
        const asset_category_t cat = classify_extension(ext);
        if (cat == ASSET_CAT_ALL) continue;

        const std::string full = it->path().string();
        const std::string name = it->path().filename().string();
        const uint64_t fsize = static_cast<uint64_t>(it->file_size(ec));
        const std::string meta = "ASSET=" + name + "|CAT=" + std::to_string(static_cast<int>(cat)) +
                                 "|SIZE=" + std::to_string(fsize) + "|PATH=" + full + "|ORIGIN=Imported";
        arena_.append(meta, static_cast<uint16_t>(cat), nullptr);

        std::lock_guard<std::mutex> lock(mutex_);
        AssetMetaRecord rec{};
        rec.asset_id = next_asset_id_++;
        rec.category = cat;
        rec.size_bytes = fsize;
        rec.file_path = full;
        rec.file_name = name;
        rec.tags_csv = ext.substr(1);
        rec.origin = "Imported";
        rec.description = "Indexed from " + std::string(root_folder);
        rec.hash = SparseMmapArena::compute_simhash(name + " " + rec.tags_csv + " " + rec.description);
        records_.push_back(std::move(rec));
        ++count;
    }

    if (out_total_indexed) *out_total_indexed = count;
    scratchpad_.post("proot", fiber_id(), ("Indexed " + std::to_string(count) + " assets into assets.mmap").c_str());
    return IZANAMI_OK;
}

int32_t AssetLibrary::register_generated(asset_category_t category,
                                         const char* file_path,
                                         const char* tags_csv,
                                         const char* description,
                                         const char* origin_label) noexcept {
    if (!file_path || file_path[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    const std::filesystem::path p(file_path);
    std::error_code ec;
    const uint64_t fsize = std::filesystem::exists(p, ec) ? static_cast<uint64_t>(std::filesystem::file_size(p, ec)) : 0;

    AssetMetaRecord rec{};
    rec.category = (category == ASSET_CAT_ALL) ? classify_extension(lower_ext(p)) : category;
    rec.size_bytes = fsize;
    rec.file_path = file_path;
    rec.file_name = p.filename().string();
    rec.tags_csv = tags_csv ? tags_csv : "";
    rec.origin = origin_label ? origin_label : "Generated";
    rec.description = description ? description : "";
    rec.hash = SparseMmapArena::compute_simhash(rec.file_name + " " + rec.tags_csv + " " + rec.description);

    const std::string meta = "ASSET=" + rec.file_name + "|CAT=" + std::to_string(static_cast<int>(rec.category)) +
                             "|TAGS=" + rec.tags_csv + "|ORIGIN=" + rec.origin + "|DESC=" + rec.description;
    arena_.append(meta, static_cast<uint16_t>(rec.category), nullptr);

    std::lock_guard<std::mutex> lock(mutex_);
    rec.asset_id = next_asset_id_++;
    records_.push_back(std::move(rec));
    return IZANAMI_OK;
}

int32_t AssetLibrary::query(asset_category_t category,
                            const char* search_query,
                            uint32_t top_k,
                            char* out_json_buf,
                            size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len == 0) return IZANAMI_ERR_INVALID_ARG;
    const std::string q = search_query ? search_query : "";
    const SimHash256 qhash = SparseMmapArena::compute_simhash(q);

    struct Scored {
        const AssetMetaRecord* rec;
        float score;
    };
    std::vector<Scored> matches;

    std::lock_guard<std::mutex> lock(mutex_);
    for (const auto& rec : records_) {
        if (category != ASSET_CAT_ALL && rec.category != category) continue;
        float score = 1.0f;
        if (!q.empty()) {
            const uint32_t dist = SparseMmapArena::hamming_distance(qhash, rec.hash);
            score = 1.0f - (static_cast<float>(dist) / 256.0f);
            if (rec.file_name.find(q) != std::string::npos || rec.tags_csv.find(q) != std::string::npos ||
                rec.description.find(q) != std::string::npos) {
                score += 0.5f;
            }
        }
        matches.push_back({&rec, score});
    }

    std::sort(matches.begin(), matches.end(), [](const Scored& a, const Scored& b) {
        return a.score > b.score;
    });

    const size_t limit = (top_k == 0) ? matches.size() : std::min<size_t>(top_k, matches.size());
    std::string json = "[";
    for (size_t i = 0; i < limit; ++i) {
        if (i > 0) json += ",";
        const auto* r = matches[i].rec;
        json += "{\"id\":" + std::to_string(r->asset_id) +
                ",\"category\":" + std::to_string(static_cast<int>(r->category)) +
                ",\"name\":\"" + json_escape(r->file_name) +
                "\",\"path\":\"" + json_escape(r->file_path) +
                "\",\"size\":" + std::to_string(r->size_bytes) +
                ",\"tags\":\"" + json_escape(r->tags_csv) +
                "\",\"origin\":\"" + json_escape(r->origin) +
                "\",\"desc\":\"" + json_escape(r->description) + "\"}";
    }
    json += "]";
    return copy_json(json, out_json_buf, buf_len);
}

int32_t AssetLibrary::send_to_target(uint32_t asset_id, const char* target_tool) noexcept {
    if (!target_tool || target_tool[0] == '\0') return IZANAMI_ERR_INVALID_ARG;
    std::string path;
    on_navigate_internal_fn cb = nullptr;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        cb = nav_cb_;
        for (const auto& r : records_) {
            if (r.asset_id == asset_id) {
                path = r.file_path;
                break;
            }
        }
    }
    if (path.empty()) return IZANAMI_ERR_INVALID_ARG;
    const std::string tool(target_tool);
    scratchpad_.post("proot", fiber_id(), ("Sent asset #" + std::to_string(asset_id) + " to " + tool).c_str());

    if (cb) {
        const std::string payload = "{\"asset_path\":\"" + json_escape(path) + "\"}";
        if (tool == "godot" || tool == "blender") cb("godot_blender_studio", payload.c_str());
        else if (tool == "vscodroid") cb("vscodroid", payload.c_str());
        else if (tool == "avatar_skin") cb("orb_skin", payload.c_str());
    }
    return IZANAMI_OK;
}

} // namespace izanami
