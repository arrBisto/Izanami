#include "offline_apk_builder.hpp"

#include <algorithm>
#include <cctype>
#include <cstdio>
#include <cstring>
#include <filesystem>
#include <fstream>

namespace izanami {

namespace {

bool is_safe_path_token(const char* s) noexcept {
    if (!s || s[0] == '\0') return false;
    const std::string p(s);
    if (p.size() > 512) return false;
    if (p.find("..") != std::string::npos) return false;
    for (char c : p) {
        if (c == ';' || c == '|' || c == '&' || c == '$' || c == '`' ||
            c == '\n' || c == '\r' || c == '<' || c == '>' || c == '\"' || c == '\'') {
            return false;
        }
    }
    return true;
}

int32_t write_cstr(const std::string& src, char* dst, size_t dst_len) noexcept {
    if (!dst || dst_len == 0) return IZANAMI_ERR_INVALID_ARG;
    const size_t n = std::min(src.size(), dst_len - 1);
    if (n > 0) std::memcpy(dst, src.data(), n);
    dst[n] = '\0';
    return IZANAMI_OK;
}

} // namespace

OfflineApkBuilder::OfflineApkBuilder(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

void OfflineApkBuilder::set_workspace_dir(const std::string& workspace_dir) noexcept {
    workspace_dir_ = workspace_dir;
    std::error_code ec;
    std::filesystem::create_directories(workspace_dir_ + "/exports", ec);
}

int32_t OfflineApkBuilder::compile_offline(const char* project_dir,
                                           const char* project_type,
                                           const char* out_apk_path,
                                           char* out_build_log,
                                           size_t log_len) noexcept {
    if (!is_safe_path_token(project_dir) || !project_type || !is_safe_path_token(out_apk_path)) {
        write_cstr("[apk-offline] ERROR: Invalid or unsafe path arguments.", out_build_log, log_len);
        return IZANAMI_ERR_INVALID_ARG;
    }

    const std::string ptype(project_type);
    if (ptype != "godot" && ptype != "android_native") {
        write_cstr("[apk-offline] ERROR: project_type must be 'godot' or 'android_native'.", out_build_log, log_len);
        return IZANAMI_ERR_INVALID_ARG;
    }

    std::error_code ec;
    const std::filesystem::path out_p(out_apk_path);
    if (!out_p.parent_path().empty()) {
        std::filesystem::create_directories(out_p.parent_path(), ec);
    }

    const std::string script_path = workspace_dir_.empty()
        ? "/shared/workspace/scripts/build_apk_offline.sh"
        : (workspace_dir_ + "/scripts/build_apk_offline.sh");

    std::string log;
    log += "[apk-offline] Pipeline: " + ptype + "\n";
    log += "[apk-offline] Project: " + std::string(project_dir) + "\n";
    log += "[apk-offline] Output: " + std::string(out_apk_path) + "\n";
    log += "[apk-offline] SDK: /opt/android-offline-sdk/ (aapt2, d8, zipalign, apksigner, android-35.jar)\n";

    // Write reproducible offline build job manifest for proot worker daemon execution
    const std::string job_path = (workspace_dir_.empty() ? "/shared/workspace" : workspace_dir_) + "/exports/last_apk_build.sh";
    std::ofstream ofs(job_path, std::ios::trunc);
    if (ofs.is_open()) {
        ofs << "#!/usr/bin/env bash\nset -euo pipefail\n"
            << "exec bash \"" << script_path << "\" \""
            << project_dir << "\" \"" << ptype << "\" \"" << out_apk_path << "\"\n";
    }

    log += "[apk-offline] Staged offline build job: " + job_path + "\n";
    if (ptype == "godot") {
        log += "[apk-offline] Steps: godot --headless --export-release Android -> zipalign -> apksigner\n";
    } else {
        log += "[apk-offline] Steps: clang++ arm64-v8a -> aapt2 -> javac/d8 -> zip -> zipalign -> apksigner\n";
    }
    log += "[apk-offline] Zero internet required. Ready for sandbox worker dispatch.\n";

    scratchpad_.post("proot", "apk.offline", ("Staged " + ptype + " APK build -> " + out_p.filename().string()).c_str());
    if (out_build_log && log_len > 0) {
        write_cstr(log, out_build_log, log_len);
    }
    return IZANAMI_OK;
}

} // namespace izanami
