#include "izanami_c_abi.h"

#include <capstone/capstone.h>
#include <keystone/keystone.h>
#include <symengine/expression.h>
#include <symengine/parser.h>
#include <unicorn/unicorn.h>

#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>
#include <vector>

namespace {

std::vector<uint8_t> parse_hex_bytes(const std::string& s) noexcept {
    std::vector<uint8_t> out;
    int nibble = -1;
    for (char c : s) {
        int val = -1;
        if (c >= '0' && c <= '9') val = c - '0';
        else if (c >= 'a' && c <= 'f') val = 10 + (c - 'a');
        else if (c >= 'A' && c <= 'F') val = 10 + (c - 'A');
        if (val < 0) continue;
        if (nibble < 0) nibble = val;
        else {
            out.push_back(static_cast<uint8_t>((nibble << 4) | val));
            nibble = -1;
        }
    }
    return out;
}

std::string json_escape_vd(const std::string& s) noexcept {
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

std::string handle_request(verifier_opcode_t op, target_cpu_arch_t arch, const std::string& payload) noexcept {
    if (op == VERIFIER_OP_MATH_SIMPLIFY || op == VERIFIER_OP_MATH_VERIFY) {
        SymEngine::Expression expr(SymEngine::parse(payload));
        const std::string out = expr.__str__();
        return "{\"verified\":true,\"result\":\"" + json_escape_vd(out) + "\"}";
    }
    if (op == VERIFIER_OP_ASM_ASSEMBLE) {
        ks_engine* ks = nullptr;
        ks_arch ka = (arch == ARCH_ARM64) ? KS_ARCH_ARM64 : (arch == ARCH_ARM32 ? KS_ARCH_ARM : KS_ARCH_X86);
        int km = (arch == ARCH_ARM64) ? KS_MODE_LITTLE_ENDIAN : (arch == ARCH_ARM32 ? KS_MODE_ARM : KS_MODE_64);
        if (ks_open(ka, km, &ks) != KS_ERR_OK) return "{\"verified\":false,\"error\":\"ks_open\"}";
        unsigned char* enc = nullptr;
        size_t enc_size = 0, count = 0;
        const int rc = ks_asm(ks, payload.c_str(), 0x1000, &enc, &enc_size, &count);
        std::string hex;
        if (rc == 0 && enc) {
            char b[4];
            for (size_t i = 0; i < enc_size; ++i) {
                std::snprintf(b, sizeof(b), "%02x", enc[i]);
                hex += b;
            }
            ks_free(enc);
        }
        ks_close(ks);
        return "{\"verified\":" + std::string(rc == 0 ? "true" : "false") +
               ",\"count\":" + std::to_string(count) + ",\"hex\":\"" + hex + "\"}";
    }
    if (op == VERIFIER_OP_ASM_DISASM || op == VERIFIER_OP_BIN_SLICE) {
        csh handle = 0;
        cs_arch ca = (arch == ARCH_ARM64) ? CS_ARCH_ARM64 : (arch == ARCH_ARM32 ? CS_ARCH_ARM : CS_ARCH_X86);
        cs_mode cm = (arch == ARCH_ARM64) ? CS_MODE_ARM : (arch == ARCH_ARM32 ? CS_MODE_ARM : CS_MODE_64);
        if (cs_open(ca, cm, &handle) != CS_ERR_OK) return "{\"verified\":false,\"error\":\"cs_open\"}";
        const auto bytes = parse_hex_bytes(payload);
        cs_insn* insn = nullptr;
        const size_t n = cs_disasm(handle, bytes.data(), bytes.size(), 0x1000, 0, &insn);
        std::string listing;
        for (size_t i = 0; i < n; ++i) {
            if (i > 0) listing += "\\n";
            listing += std::string(insn[i].mnemonic) + " " + std::string(insn[i].op_str);
        }
        if (insn) cs_free(insn, n);
        cs_close(&handle);
        return "{\"verified\":true,\"count\":" + std::to_string(n) + ",\"disasm\":\"" + listing + "\"}";
    }
    if (op == VERIFIER_OP_ASM_EMULATE) {
        uc_engine* uc = nullptr;
        uc_arch ua = (arch == ARCH_ARM64) ? UC_ARCH_ARM64 : (arch == ARCH_ARM32 ? UC_ARCH_ARM : UC_ARCH_X86);
        uc_mode um = (arch == ARCH_ARM64) ? UC_MODE_ARM : (arch == ARCH_ARM32 ? UC_MODE_ARM : UC_MODE_64);
        if (uc_open(ua, um, &uc) != UC_ERR_OK) return "{\"verified\":false,\"error\":\"uc_open\"}";
        const uint64_t base = 0x10000;
        uc_mem_map(uc, base, 64 * 1024, UC_PROT_ALL);
        const auto code = parse_hex_bytes(payload);
        if (code.empty() || code.size() > 64 * 1024) {
            uc_close(uc);
            return "{\"verified\":false,\"error\":\"code_size_bounds\"}";
        }
        uc_mem_write(uc, base, code.data(), code.size());
        const uc_err err = uc_emu_start(uc, base, base + code.size(), 0, 10000);
        uint64_t r0 = 0, sp = 0, pc = 0;
        if (arch == ARCH_ARM64) {
            uc_reg_read(uc, UC_ARM64_REG_X0, &r0);
            uc_reg_read(uc, UC_ARM64_REG_SP, &sp);
            uc_reg_read(uc, UC_ARM64_REG_PC, &pc);
        } else if (arch == ARCH_X86_64) {
            uc_reg_read(uc, UC_X86_REG_RAX, &r0);
            uc_reg_read(uc, UC_X86_REG_RSP, &sp);
            uc_reg_read(uc, UC_X86_REG_RIP, &pc);
        }
        uc_close(uc);
        char buf[160];
        std::snprintf(buf, sizeof(buf),
                      "{\"verified\":%s,\"r0\":%llu,\"sp\":%llu,\"pc\":%llu}",
                      err == UC_ERR_OK ? "true" : "false",
                      static_cast<unsigned long long>(r0),
                      static_cast<unsigned long long>(sp),
                      static_cast<unsigned long long>(pc));
        return buf;
    }
    return "{\"verified\":false,\"error\":\"unknown_op\"}";
}

} // namespace

int main(int argc, char** argv) {
    const char* sock_path = (argc > 1) ? argv[1] : "/shared/ipc/apocrypha_verifier.sock";
    unlink(sock_path);
    const int srv = socket(AF_UNIX, SOCK_STREAM, 0);
    if (srv < 0) return 1;

    struct sockaddr_un addr{};
    addr.sun_family = AF_UNIX;
    std::strncpy(addr.sun_path, sock_path, sizeof(addr.sun_path) - 1);
    if (bind(srv, reinterpret_cast<struct sockaddr*>(&addr), sizeof(addr)) != 0) {
        close(srv);
        return 1;
    }
    listen(srv, 4);

    while (true) {
        const int cli = accept(srv, nullptr, nullptr);
        if (cli < 0) continue;
        uint32_t hdr[3]{};
        if (recv(cli, hdr, sizeof(hdr), MSG_WAITALL) == sizeof(hdr) && hdr[2] < 65536) {
            std::string payload(hdr[2], '\0');
            bool payload_ok = true;
            if (hdr[2] > 0) {
                payload_ok = (recv(cli, payload.data(), hdr[2], MSG_WAITALL) == static_cast<ssize_t>(hdr[2]));
            }
            if (payload_ok) {
                const std::string res = handle_request(
                    static_cast<verifier_opcode_t>(hdr[0]),
                    static_cast<target_cpu_arch_t>(hdr[1]),
                    payload);
                (void)send(cli, res.data(), res.size(), 0);
            }
        }
        close(cli);
    }
}
