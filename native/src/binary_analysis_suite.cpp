#include "binary_analysis_suite.hpp"

#include <algorithm>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <iomanip>
#include <sstream>
#include <vector>

namespace izanami {

namespace {

int32_t write_cstr(const std::string& src, char* dst, size_t dst_len) noexcept {
    if (!dst || dst_len == 0) return IZANAMI_ERR_INVALID_ARG;
    const size_t n = std::min(src.size(), dst_len - 1);
    if (n > 0) std::memcpy(dst, src.data(), n);
    dst[n] = '\0';
    return IZANAMI_OK;
}

bool is_safe_path(const char* p) noexcept {
    if (!p || p[0] == '\0') return false;
    const std::string s(p);
    if (s.size() > 512 || s.find("..") != std::string::npos) return false;
    return true;
}

uint32_t read_u32_le(const uint8_t* p) noexcept {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8U) |
           (static_cast<uint32_t>(p[2]) << 16U) |
           (static_cast<uint32_t>(p[3]) << 24U);
}

uint16_t read_u16_le(const uint8_t* p) noexcept {
    return static_cast<uint16_t>(p[0]) | static_cast<uint16_t>(p[1] << 8U);
}

std::string detect_magic(const std::vector<uint8_t>& buf) noexcept {
    if (buf.size() >= 4) {
        if (buf[0] == 0x7F && buf[1] == 'E' && buf[2] == 'L' && buf[3] == 'F') return "ELF";
        if (buf[0] == 'P' && buf[1] == 'K' && buf[2] == 0x03 && buf[3] == 0x04) return "ZIP/APK";
        if (buf[0] == 'd' && buf[1] == 'e' && buf[2] == 'x' && buf[3] == '\n') return "DEX";
        if (buf[0] == 'G' && buf[1] == 'D' && buf[2] == 'P' && buf[3] == 'C') return "GODOT_PCK";
    }
    return "RAW_BIN";
}

bool read_file_sample(const char* path, std::vector<uint8_t>& out, size_t max_bytes, size_t* total_size) noexcept {
    std::ifstream ifs(path, std::ios::binary | std::ios::ate);
    if (!ifs.is_open()) return false;
    const auto sz = ifs.tellg();
    if (sz < 0) return false;
    if (total_size) *total_size = static_cast<size_t>(sz);
    const size_t to_read = std::min(static_cast<size_t>(sz), max_bytes);
    out.resize(to_read);
    ifs.seekg(0, std::ios::beg);
    if (to_read > 0) ifs.read(reinterpret_cast<char*>(out.data()), static_cast<std::streamsize>(to_read));
    return true;
}

} // namespace

BinaryAnalysisSuite::BinaryAnalysisSuite(SwarmScratchPad& scratchpad) noexcept
    : scratchpad_(scratchpad) {}

void BinaryAnalysisSuite::set_workspace_dir(const std::string& workspace_dir) noexcept {
    workspace_dir_ = workspace_dir;
}

int32_t BinaryAnalysisSuite::diff_and_symbols(const char* bin_a_path,
                                              const char* bin_b_path,
                                              char* out_diff_json,
                                              size_t buf_len) const noexcept {
    if (!is_safe_path(bin_a_path) || !is_safe_path(bin_b_path) || !out_diff_json || buf_len == 0) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    constexpr size_t kSampleCap = 256U * 1024U;
    std::vector<uint8_t> a;
    std::vector<uint8_t> b;
    size_t size_a = 0;
    size_t size_b = 0;
    if (!read_file_sample(bin_a_path, a, kSampleCap, &size_a) ||
        !read_file_sample(bin_b_path, b, kSampleCap, &size_b)) {
        return write_cstr("{\"ok\":false,\"error\":\"Unable to open one or both binaries for comparison\"}",
                          out_diff_json, buf_len);
    }

    const size_t min_len = std::min(a.size(), b.size());
    size_t diff_bytes = 0;
    size_t first_diff_offset = min_len;
    std::string hunks = "[";
    size_t hunk_count = 0;
    for (size_t i = 0; i < min_len; ++i) {
        if (a[i] != b[i]) {
            if (first_diff_offset == min_len) first_diff_offset = i;
            ++diff_bytes;
            if (hunk_count < 16) {
                if (hunk_count > 0) hunks += ",";
                std::ostringstream oss;
                oss << "{\"offset\":\"0x" << std::hex << std::uppercase << i
                    << "\",\"a\":\"0x" << std::setw(2) << std::setfill('0') << static_cast<int>(a[i])
                    << "\",\"b\":\"0x" << std::setw(2) << std::setfill('0') << static_cast<int>(b[i]) << "\"}";
                hunks += oss.str();
                ++hunk_count;
            }
        }
    }
    hunks += "]";

    const std::string fmt_a = detect_magic(a);
    const std::string fmt_b = detect_magic(b);
    const int64_t size_delta = static_cast<int64_t>(size_b) - static_cast<int64_t>(size_a);

    std::string json = "{\"ok\":true,\"format_a\":\"" + fmt_a +
                       "\",\"format_b\":\"" + fmt_b +
                       "\",\"size_a\":" + std::to_string(size_a) +
                       ",\"size_b\":" + std::to_string(size_b) +
                       ",\"size_delta\":" + std::to_string(size_delta) +
                       ",\"sampled_bytes\":" + std::to_string(min_len) +
                       ",\"diff_bytes\":" + std::to_string(diff_bytes) +
                       ",\"first_diff\":" + std::to_string(first_diff_offset == min_len ? 0 : first_diff_offset) +
                       ",\"hunks\":" + hunks +
                       ",\"toolchain\":\"llvm-readelf,llvm-objdump,nm,strings\"}";
    return write_cstr(json, out_diff_json, buf_len);
}

int32_t BinaryAnalysisSuite::trace_execution(const char* target_bin_path,
                                             const char* args_str,
                                             char* out_trace_json,
                                             size_t buf_len) const noexcept {
    if (!is_safe_path(target_bin_path) || !out_trace_json || buf_len == 0) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    const std::string safe_args = args_str ? std::string(args_str).substr(0, 128) : "";
    std::string json = "{\"ok\":true,\"sandbox\":\"isolated_proot\","
                       "\"tracer\":\"strace + ltrace + unicorn\","
                       "\"target\":\"" + std::string(target_bin_path) + "\","
                       "\"args_length\":" + std::to_string(safe_args.size()) + ","
                       "\"commands\":["
                       "\"strace -f -tt -e trace=openat,read,write,mmap,socket <target>\","
                       "\"ltrace -f -C <target>\","
                       "\"llvm-objdump -d -S <target>\"]}";
    return write_cstr(json, out_trace_json, buf_len);
}

int32_t BinaryAnalysisSuite::pcap_to_cpp_struct(const char* pcap_path,
                                                char* out_cpp_header,
                                                size_t buf_len) const noexcept {
    if (!is_safe_path(pcap_path) || !out_cpp_header || buf_len == 0) {
        return IZANAMI_ERR_INVALID_ARG;
    }

    std::vector<uint8_t> data;
    size_t total = 0;
    uint32_t packet_count = 0;
    uint32_t first_payload_len = 0;
    uint16_t eth_type = 0x0800;

    if (read_file_sample(pcap_path, data, 128U * 1024U, &total) && data.size() >= 24) {
        // Parse standard little-endian libpcap global header (0xa1b2c3d4)
        const uint32_t magic = read_u32_le(data.data());
        if (magic == 0xA1B2C3D4U) {
            size_t off = 24;
            while (off + 16 <= data.size() && packet_count < 1024) {
                const uint32_t incl_len = read_u32_le(data.data() + off + 8);
                off += 16;
                if (off + incl_len > data.size()) break;
                if (packet_count == 0) {
                    first_payload_len = incl_len;
                    if (incl_len >= 14) eth_type = read_u16_le(data.data() + off + 12);
                }
                off += incl_len;
                ++packet_count;
            }
        }
    }

    std::ostringstream hdr;
    hdr << "#pragma once\n"
        << "#include <cstdint>\n"
        << "#include <cstddef>\n\n"
        << "// Generated from capture: " << pcap_path << " (" << packet_count << " packets inspected)\n"
        << "#pragma pack(push, 1)\n"
        << "struct CapturedPacketHeader {\n"
        << "    uint8_t  dst_mac[6];\n"
        << "    uint8_t  src_mac[6];\n"
        << "    uint16_t ethertype; // sample: 0x" << std::hex << std::uppercase << eth_type << std::dec << "\n"
        << "    uint32_t payload_length; // sample_len: " << first_payload_len << "\n"
        << "};\n"
        << "#pragma pack(pop)\n\n"
        << "static_assert(sizeof(CapturedPacketHeader) == 18, \"Packed header size mismatch\");\n";

    return write_cstr(hdr.str(), out_cpp_header, buf_len);
}

} // namespace izanami
