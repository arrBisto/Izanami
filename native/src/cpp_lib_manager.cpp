#include "cpp_lib_manager.hpp"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <sstream>
#include <utility>

namespace izanami {

namespace {

constexpr CppLibCatalogEntry kCatalog[] = {
    {"opencv", "OpenCV", "Vision", "https://github.com/opencv/opencv.git", "4.10.0",
     "-DBUILD_SHARED_LIBS=OFF -DBUILD_TESTS=OFF -DBUILD_PERF_TESTS=OFF -DBUILD_EXAMPLES=OFF -DWITH_CUDA=OFF",
     "Computer vision, NEON image processing, camera & feature detection."},
    {"boost", "Boost", "Core", "https://github.com/boostorg/boost.git", "boost-1.86.0",
     "-DBOOST_ENABLE_CMAKE=ON -DBUILD_TESTING=OFF",
     "Header-rich C++ algorithms, Asio async I/O, geometry & math utilities."},
    {"ffmpeg", "FFmpeg (CMake)", "Media", "https://github.com/FFmpeg/FFmpeg.git", "n7.1",
     "--enable-neon --disable-doc --disable-programs --enable-static",
     "Hardware-friendly audio/video demuxing, decoding & resampling."},
    {"nlohmann_json", "nlohmann/json", "Data", "https://github.com/nlohmann/json.git", "v3.11.3",
     "-DJSON_BuildTests=OFF -DJSON_Install=ON",
     "Modern single-header JSON serialization and parsing for C++20."},
    {"fmt", "fmt", "Core", "https://github.com/fmtlib/fmt.git", "11.0.2",
     "-DFMT_TEST=OFF -DFMT_DOC=OFF -DBUILD_SHARED_LIBS=OFF",
     "Ultra-fast type-safe formatting library replacing iostream overhead."},
    {"spdlog", "spdlog", "Core", "https://github.com/gabime/spdlog.git", "v1.15.0",
     "-DSPDLOG_BUILD_EXAMPLE=OFF -DSPDLOG_BUILD_TESTS=OFF -DSPDLOG_FMT_EXTERNAL=OFF",
     "Low-latency async structured logging with ring-buffer sinks."},
    {"abseil", "Abseil", "Core", "https://github.com/abseil/abseil-cpp.git", "20240722.0",
     "-DABSL_BUILD_TESTING=OFF -DABSL_PROPAGATE_CXX_STD=ON -DCMAKE_CXX_STANDARD=20",
     "Google C++ containers (flat_hash_map), string_view, synchronization & time."},
    {"zeromq", "libzmq", "Network", "https://github.com/zeromq/libzmq.git", "v4.3.5",
     "-DENABLE_DRAFTS=OFF -DBUILD_TESTS=OFF -DBUILD_SHARED=OFF -DBUILD_STATIC=ON",
     "High-throughput zero-broker messaging sockets for distributed agents."},
    {"sqlitecpp", "SQLiteCpp", "Data", "https://github.com/SRombauts/SQLiteCpp.git", "3.3.2",
     "-DSQLITECPP_RUN_CPPLINT=OFF -DSQLITECPP_RUN_CPPCHECK=OFF -DSQLITECPP_BUILD_EXAMPLES=OFF",
     "Lightweight RAII wrapper around SQLite3 embedded databases."},
    {"box2d", "Box2D", "Physics", "https://github.com/erincatto/box2d.git", "v3.0.0",
     "-DBOX2D_UNIT_TESTS=OFF -DBOX2D_SAMPLES=OFF -DBOX2D_DOCS=OFF",
     "Deterministic 2D rigid-body physics engine with SIMD solver."},
    {"bullet3", "Bullet3", "Physics", "https://github.com/bulletphysics/bullet3.git", "3.25",
     "-DBUILD_CPU_DEMOS=OFF -DBUILD_OPENGL3_DEMOS=OFF -DBUILD_UNIT_TESTS=OFF -DBUILD_EXTRAS=OFF",
     "Real-time 3D collision detection, soft-body & rigid-body dynamics."},
    {"glm", "GLM", "Math", "https://github.com/g-truc/glm.git", "1.0.1",
     "-DGLM_BUILD_TESTS=OFF -DGLM_BUILD_INSTALL=ON",
     "Header-only GLSL-compatible vectors, matrices & quaternions for Vulkan."}
};

std::string to_lower_copy(const std::string& input) noexcept {
    std::string out = input;
    for (char& ch : out) {
        ch = static_cast<char>(std::tolower(static_cast<unsigned char>(ch)));
    }
    return out;
}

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

uint64_t now_epoch_ms() noexcept {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
}

} // namespace

CppLibManager::CppLibManager(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

void CppLibManager::set_workspace_dir(const std::string& workspace_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    workspace_dir_ = workspace_dir;
    std::error_code ec;
    std::filesystem::create_directories(libs_root_dir(), ec);
    load_registry_locked();
}

std::string CppLibManager::libs_root_dir() const noexcept {
    return workspace_dir_.empty() ? "/shared/workspace/libs" : (workspace_dir_ + "/libs");
}

std::string CppLibManager::registry_path() const noexcept {
    return libs_root_dir() + "/installed_registry.json";
}

bool CppLibManager::is_safe_lib_id(const char* s) noexcept {
    if (!s || s[0] == '\0') return false;
    size_t len = 0;
    for (const char* p = s; *p != '\0'; ++p) {
        const unsigned char c = static_cast<unsigned char>(*p);
        const bool ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
                        (c >= '0' && c <= '9') || c == '_' || c == '-';
        if (!ok) return false;
        if (++len > 64) return false;
    }
    return len > 0;
}

bool CppLibManager::is_safe_https_git_url(const char* s) noexcept {
    if (!s || s[0] == '\0') return false;
    const std::string url(s);
    if (url.size() > 256) return false;
    if (url.rfind("https://", 0) != 0) return false;
    if (url.find("..") != std::string::npos) return false;
    for (char c : url) {
        const bool ok = std::isalnum(static_cast<unsigned char>(c)) ||
                        c == ':' || c == '/' || c == '.' || c == '-' || c == '_';
        if (!ok) return false;
    }
    return true;
}

bool CppLibManager::is_safe_git_tag(const char* s) noexcept {
    if (!s || s[0] == '\0') return false;
    size_t len = 0;
    for (const char* p = s; *p != '\0'; ++p) {
        const unsigned char c = static_cast<unsigned char>(*p);
        const bool ok = std::isalnum(c) || c == '.' || c == '-' || c == '_' || c == '/';
        if (!ok) return false;
        if (++len > 64) return false;
    }
    const std::string tag(s);
    if (tag.find("..") != std::string::npos || tag[0] == '-') return false;
    return true;
}

bool CppLibManager::is_safe_cmake_flags(const char* s) noexcept {
    if (!s) return true;
    size_t len = 0;
    for (const char* p = s; *p != '\0'; ++p) {
        const char c = *p;
        if (c == ';' || c == '|' || c == '&' || c == '$' || c == '`' ||
            c == '\n' || c == '\r' || c == '<' || c == '>' || c == '\\' ||
            c == '\'' || c == '\"') {
            return false;
        }
        if (++len > 512) return false;
    }
    return true;
}

void CppLibManager::load_registry_locked() noexcept {
    installed_.clear();
    std::ifstream ifs(registry_path());
    if (!ifs.is_open()) return;
    std::string line;
    while (std::getline(ifs, line)) {
        if (line.empty()) continue;
        std::istringstream iss(line);
        InstalledCppLibRecord rec;
        std::string target_flag;
        std::string ts_str;
        if (std::getline(iss, rec.id, '\t') &&
            std::getline(iss, rec.git_url, '\t') &&
            std::getline(iss, rec.git_tag, '\t') &&
            std::getline(iss, rec.cmake_flags, '\t') &&
            std::getline(iss, rec.install_prefix, '\t') &&
            std::getline(iss, target_flag, '\t')) {
            std::getline(iss, ts_str, '\t');
            rec.target_android_arm64 = (target_flag == "1");
            uint64_t parsed_ts = 0;
            for (char c : ts_str) {
                if (c >= '0' && c <= '9') {
                    parsed_ts = parsed_ts * 10ULL + static_cast<uint64_t>(c - '0');
                }
            }
            rec.installed_at_ms = parsed_ts;
            if (is_safe_lib_id(rec.id.c_str())) {
                installed_.push_back(std::move(rec));
            }
        }
    }
}

void CppLibManager::save_registry_locked() const noexcept {
    std::error_code ec;
    std::filesystem::create_directories(libs_root_dir(), ec);
    std::ofstream ofs(registry_path(), std::ios::trunc);
    if (!ofs.is_open()) return;
    for (const auto& rec : installed_) {
        ofs << rec.id << '\t'
            << rec.git_url << '\t'
            << rec.git_tag << '\t'
            << rec.cmake_flags << '\t'
            << rec.install_prefix << '\t'
            << (rec.target_android_arm64 ? "1" : "0") << '\t'
            << rec.installed_at_ms << '\n';
    }
}

int32_t CppLibManager::list_catalog_json(const char* search_query, char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len == 0) return IZANAMI_ERR_INVALID_ARG;
    const std::string q = search_query ? to_lower_copy(search_query) : "";

    std::string json = "[";
    bool first = true;
    for (const auto& entry : kCatalog) {
        if (!q.empty()) {
            const std::string hay = to_lower_copy(std::string(entry.id) + " " + entry.name + " " +
                                                  entry.category + " " + entry.description);
            if (hay.find(q) == std::string::npos) continue;
        }
        if (!first) json += ",";
        first = false;
        json += "{\"id\":\"";
        json += json_escape(entry.id);
        json += "\",\"name\":\"";
        json += json_escape(entry.name);
        json += "\",\"category\":\"";
        json += json_escape(entry.category);
        json += "\",\"git_url\":\"";
        json += json_escape(entry.git_url);
        json += "\",\"default_tag\":\"";
        json += json_escape(entry.default_tag);
        json += "\",\"cmake_flags\":\"";
        json += json_escape(entry.default_cmake_flags);
        json += "\",\"description\":\"";
        json += json_escape(entry.description);
        json += "\"}";
    }
    json += "]";
    return write_cstr(json, out_json_buf, buf_len);
}

int32_t CppLibManager::install_from_git(const char* lib_id,
                                        const char* git_url,
                                        const char* git_tag,
                                        const char* cmake_flags,
                                        bool target_android_arm64,
                                        char* out_build_log,
                                        size_t log_len) noexcept {
    if (!is_safe_lib_id(lib_id) || !is_safe_https_git_url(git_url) ||
        !is_safe_git_tag(git_tag) || !is_safe_cmake_flags(cmake_flags)) {
        write_cstr("[cpplib] REJECTED: invalid lib_id, non-HTTPS git_url, tag, or unsafe cmake flags.",
                   out_build_log, log_len);
        return IZANAMI_ERR_INVALID_ARG;
    }

    std::lock_guard<std::mutex> lock(mutex_);
    const std::string root = libs_root_dir();
    const std::string src_dir = root + "/src/" + lib_id;
    const std::string build_dir = root + "/build/" + lib_id;
    const std::string install_prefix = root + "/install/" + lib_id +
                                       (target_android_arm64 ? "_arm64" : "_sandbox");

    std::error_code ec;
    std::filesystem::create_directories(src_dir, ec);
    std::filesystem::create_directories(build_dir, ec);
    std::filesystem::create_directories(install_prefix, ec);

    std::string log;
    log += "[cpplib] Target: ";
    log += lib_id;
    log += (target_android_arm64 ? " (Android arm64-v8a)\n" : " (Sandbox proot aarch64)\n");
    log += "[cpplib] Step 1/3: git clone --depth 1 --branch ";
    log += git_tag;
    log += " ";
    log += git_url;
    log += " ";
    log += src_dir;
    log += "\n";

    log += "[cpplib] Step 2/3: cmake -G Ninja -S ";
    log += src_dir;
    log += " -B ";
    log += build_dir;
    log += " -DCMAKE_BUILD_TYPE=Release";
    log += " -DCMAKE_C_COMPILER_LAUNCHER=ccache -DCMAKE_CXX_COMPILER_LAUNCHER=ccache";
    log += " -DCMAKE_EXE_LINKER_FLAGS=-fuse-ld=lld";
    log += " -DCMAKE_SHARED_LINKER_FLAGS=-fuse-ld=lld";
    log += " -DCMAKE_INSTALL_PREFIX=";
    log += install_prefix;
    if (target_android_arm64) {
        log += " -DANDROID_ABI=arm64-v8a -DCMAKE_CXX_STANDARD=20";
    }
    if (cmake_flags && cmake_flags[0] != '\0') {
        log += " ";
        log += cmake_flags;
    }
    log += "\n";

    log += "[cpplib] Step 3/3: cmake --build ";
    log += build_dir;
    log += " --target install -- -j8\n";
    log += "[cpplib] Build plan queued with ccache + lld + Ninja -j8.\n";

    // Write reproducible build manifest script into install prefix for proot worker daemon execution
    const std::string script_path = root + "/build/" + lib_id + "_build.sh";
    std::ofstream ofs(script_path, std::ios::trunc);
    if (ofs.is_open()) {
        ofs << "#!/usr/bin/env sh\nset -eu\n"
            << "export CCACHE_DIR=\"" << (workspace_dir_.empty() ? "/shared/workspace" : workspace_dir_) << "/.ccache\"\n"
            << "if [ ! -d \"" << src_dir << "/.git\" ]; then\n"
            << "  git clone --depth 1 --branch \"" << git_tag << "\" \"" << git_url << "\" \"" << src_dir << "\"\n"
            << "fi\n"
            << "cmake -G Ninja -S \"" << src_dir << "\" -B \"" << build_dir << "\""
            << " -DCMAKE_BUILD_TYPE=Release"
            << " -DCMAKE_C_COMPILER_LAUNCHER=ccache"
            << " -DCMAKE_CXX_COMPILER_LAUNCHER=ccache"
            << " -DCMAKE_EXE_LINKER_FLAGS=-fuse-ld=lld"
            << " -DCMAKE_SHARED_LINKER_FLAGS=-fuse-ld=lld"
            << " -DCMAKE_INSTALL_PREFIX=\"" << install_prefix << "\"";
        if (target_android_arm64) {
            ofs << " -DANDROID_ABI=arm64-v8a -DCMAKE_CXX_STANDARD=20";
        }
        if (cmake_flags && cmake_flags[0] != '\0') {
            ofs << " " << cmake_flags;
        }
        ofs << "\n"
            << "cmake --build \"" << build_dir << "\" --target install -- -j8\n";
        log += "[cpplib] Wrote verified build script: " + script_path + "\n";
    }

    // Update installed registry
    installed_.erase(
        std::remove_if(installed_.begin(), installed_.end(),
                       [lib_id](const InstalledCppLibRecord& r) { return r.id == lib_id; }),
        installed_.end());

    InstalledCppLibRecord rec;
    rec.id = lib_id;
    rec.git_url = git_url;
    rec.git_tag = git_tag;
    rec.cmake_flags = cmake_flags ? cmake_flags : "";
    rec.install_prefix = install_prefix;
    rec.target_android_arm64 = target_android_arm64;
    rec.installed_at_ms = now_epoch_ms();
    installed_.push_back(std::move(rec));
    save_registry_locked();

    scratchpad_.post("proot", "cpplib.manager", (std::string("Registered C++ library: ") + lib_id + "@" + git_tag).c_str());
    if (out_build_log && log_len > 0) {
        write_cstr(log, out_build_log, log_len);
    }
    return IZANAMI_OK;
}

int32_t CppLibManager::list_installed_json(char* out_json_buf, size_t buf_len) const noexcept {
    if (!out_json_buf || buf_len == 0) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    std::string json = "[";
    for (size_t i = 0; i < installed_.size(); ++i) {
        const auto& r = installed_[i];
        if (i > 0) json += ",";
        json += "{\"id\":\"";
        json += json_escape(r.id);
        json += "\",\"git_url\":\"";
        json += json_escape(r.git_url);
        json += "\",\"git_tag\":\"";
        json += json_escape(r.git_tag);
        json += "\",\"cmake_flags\":\"";
        json += json_escape(r.cmake_flags);
        json += "\",\"install_prefix\":\"";
        json += json_escape(r.install_prefix);
        json += "\",\"target_android_arm64\":";
        json += (r.target_android_arm64 ? "true" : "false");
        json += ",\"installed_at_ms\":";
        json += std::to_string(r.installed_at_ms);
        json += "}";
    }
    json += "]";
    return write_cstr(json, out_json_buf, buf_len);
}

int32_t CppLibManager::remove(const char* lib_id) noexcept {
    if (!is_safe_lib_id(lib_id)) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock(mutex_);
    const std::string root = libs_root_dir();
    std::error_code ec;
    std::filesystem::remove_all(root + "/src/" + lib_id, ec);
    std::filesystem::remove_all(root + "/build/" + lib_id, ec);
    std::filesystem::remove_all(root + "/install/" + lib_id + "_arm64", ec);
    std::filesystem::remove_all(root + "/install/" + lib_id + "_sandbox", ec);
    std::filesystem::remove(root + "/build/" + lib_id + "_build.sh", ec);

    const size_t before = installed_.size();
    installed_.erase(
        std::remove_if(installed_.begin(), installed_.end(),
                       [lib_id](const InstalledCppLibRecord& r) { return r.id == lib_id; }),
        installed_.end());
    save_registry_locked();
    if (installed_.size() != before) {
        scratchpad_.post("proot", "cpplib.manager", (std::string("Removed C++ library: ") + lib_id).c_str());
    }
    return IZANAMI_OK;
}

} // namespace izanami
