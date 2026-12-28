#include "security_vault.hpp"
#include "izanami_c_abi.h"

#include <algorithm>
#include <cstring>
#include <fstream>
#include <sodium.h>
#include <utility>

namespace izanami {

SecurityVault::~SecurityVault() noexcept {
    lock();
}

void SecurityVault::set_workspace_dir(const std::string& workspace_dir) noexcept {
    std::lock_guard<std::mutex> lock_guard(mutex_);
    if (sodium_init() < 0) return;
    vault_path_ = workspace_dir + "/vault.bin";
    load_vault_locked();
}

int32_t SecurityVault::unlock_with_master(const uint8_t* master_key_32b) noexcept {
    if (!master_key_32b) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock_guard(mutex_);
    if (sodium_init() < 0) return IZANAMI_ERR_INTERNAL;

    if (!master_key_) {
        master_key_ = static_cast<uint8_t*>(sodium_malloc(crypto_secretbox_KEYBYTES));
        if (!master_key_) return IZANAMI_ERR_INTERNAL;
        sodium_mlock(master_key_, crypto_secretbox_KEYBYTES);
    }
    std::memcpy(master_key_, master_key_32b, crypto_secretbox_KEYBYTES);
    unlocked_ = true;
    load_vault_locked();
    return IZANAMI_OK;
}

void SecurityVault::lock() noexcept {
    std::lock_guard<std::mutex> lock_guard(mutex_);
    if (master_key_) {
        sodium_memzero(master_key_, crypto_secretbox_KEYBYTES);
        sodium_free(master_key_);
        master_key_ = nullptr;
    }
    unlocked_ = false;
}

bool SecurityVault::is_unlocked() const noexcept {
    std::lock_guard<std::mutex> lock_guard(mutex_);
    return unlocked_;
}

int32_t SecurityVault::store(const char* key_name, const uint8_t* secret_bytes, size_t secret_len) noexcept {
    if (!key_name || !secret_bytes || secret_len == 0) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock_guard(mutex_);
    if (!unlocked_ || !master_key_) return IZANAMI_ERR_NOT_INIT;

    CipherBlob blob;
    randombytes_buf(blob.nonce, sizeof(blob.nonce));
    blob.ciphertext.resize(secret_len + crypto_secretbox_MACBYTES);

    const int rc = crypto_secretbox_easy(
        blob.ciphertext.data(), secret_bytes, secret_len, blob.nonce, master_key_);
    if (rc != 0) return IZANAMI_ERR_INTERNAL;

    entries_[key_name] = std::move(blob);
    save_vault_locked();
    return IZANAMI_OK;
}

int32_t SecurityVault::list_keys_json(char* out_json_keys, size_t buf_len) const noexcept {
    if (!out_json_keys || buf_len < 4) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock_guard(mutex_);
    std::string json = "[";
    bool first = true;
    for (const auto& kv : entries_) {
        if (!first) json.push_back(',');
        first = false;
        json += "\"" + kv.first + "\"";
    }
    json.push_back(']');
    const size_t n = std::min(json.size(), buf_len - 1);
    std::memcpy(out_json_keys, json.data(), n);
    out_json_keys[n] = '\0';
    return IZANAMI_OK;
}

int32_t SecurityVault::delete_key(const char* key_name) noexcept {
    if (!key_name) return IZANAMI_ERR_INVALID_ARG;
    std::lock_guard<std::mutex> lock_guard(mutex_);
    entries_.erase(key_name);
    save_vault_locked();
    return IZANAMI_OK;
}

bool SecurityVault::resolve_and_inject(std::string* io_outbound_buffer,
                                       std::vector<std::string>* out_injected_secrets) const noexcept {
    if (!io_outbound_buffer) return false;
    std::lock_guard<std::mutex> lock_guard(mutex_);
    if (!unlocked_ || !master_key_) return false;

    const std::string prefix = "{{VAULT:";
    const std::string suffix = "}}";
    size_t pos = 0;
    while ((pos = io_outbound_buffer->find(prefix, pos)) != std::string::npos) {
        const size_t end = io_outbound_buffer->find(suffix, pos + prefix.size());
        if (end == std::string::npos) break;
        const std::string key = io_outbound_buffer->substr(pos + prefix.size(), end - pos - prefix.size());
        auto it = entries_.find(key);
        if (it == entries_.end() || it->second.ciphertext.size() < crypto_secretbox_MACBYTES) {
            return false;
        }
        const size_t plain_len = it->second.ciphertext.size() - crypto_secretbox_MACBYTES;
        uint8_t* tmp = static_cast<uint8_t*>(sodium_malloc(plain_len + 1));
        if (!tmp) return false;
        sodium_mlock(tmp, plain_len + 1);
        const int rc = crypto_secretbox_open_easy(
            tmp, it->second.ciphertext.data(), it->second.ciphertext.size(),
            it->second.nonce, master_key_);
        if (rc != 0) {
            sodium_memzero(tmp, plain_len + 1);
            sodium_free(tmp);
            return false;
        }
        tmp[plain_len] = '\0';
        std::string plain(reinterpret_cast<const char*>(tmp), plain_len);
        io_outbound_buffer->replace(pos, end + suffix.size() - pos, plain);
        if (out_injected_secrets) out_injected_secrets->push_back(plain);
        sodium_memzero(tmp, plain_len + 1);
        sodium_free(tmp);
        pos += plain.size();
    }
    return true;
}

void SecurityVault::scrub_secrets_from_response(std::string* io_response,
                                                const std::vector<std::string>& injected_secrets) noexcept {
    if (!io_response) return;
    for (const auto& secret : injected_secrets) {
        if (secret.size() < 4) continue;
        size_t pos = 0;
        while ((pos = io_response->find(secret, pos)) != std::string::npos) {
            io_response->replace(pos, secret.size(), "[REDACTED_VAULT_SECRET]");
            pos += 22;
        }
    }
}

bool SecurityVault::save_vault_locked() const noexcept {
    if (vault_path_.empty()) return false;
    std::ofstream ofs(vault_path_, std::ios::binary | std::ios::trunc);
    if (!ofs) return false;
    const uint32_t count = static_cast<uint32_t>(entries_.size());
    ofs.write(reinterpret_cast<const char*>(&count), sizeof(count));
    for (const auto& kv : entries_) {
        const uint32_t klen = static_cast<uint32_t>(kv.first.size());
        const uint32_t clen = static_cast<uint32_t>(kv.second.ciphertext.size());
        ofs.write(reinterpret_cast<const char*>(&klen), sizeof(klen));
        ofs.write(kv.first.data(), klen);
        ofs.write(reinterpret_cast<const char*>(kv.second.nonce), sizeof(kv.second.nonce));
        ofs.write(reinterpret_cast<const char*>(&clen), sizeof(clen));
        ofs.write(reinterpret_cast<const char*>(kv.second.ciphertext.data()), clen);
    }
    return true;
}

bool SecurityVault::load_vault_locked() noexcept {
    if (vault_path_.empty()) return false;
    std::ifstream ifs(vault_path_, std::ios::binary);
    if (!ifs) return false;
    uint32_t count = 0;
    ifs.read(reinterpret_cast<char*>(&count), sizeof(count));
    if (!ifs || count > 1024) return false;
    entries_.clear();
    for (uint32_t i = 0; i < count; ++i) {
        uint32_t klen = 0, clen = 0;
        ifs.read(reinterpret_cast<char*>(&klen), sizeof(klen));
        if (klen > 256) return false;
        std::string key(klen, '\0');
        ifs.read(key.data(), klen);
        CipherBlob blob;
        ifs.read(reinterpret_cast<char*>(blob.nonce), sizeof(blob.nonce));
        ifs.read(reinterpret_cast<char*>(&clen), sizeof(clen));
        if (clen > 65536) return false;
        blob.ciphertext.resize(clen);
        ifs.read(reinterpret_cast<char*>(blob.ciphertext.data()), clen);
        if (!ifs) return false;
        entries_[key] = std::move(blob);
    }
    return true;
}

} // namespace izanami
