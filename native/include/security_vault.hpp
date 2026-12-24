#pragma once
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace izanami {

class SecurityVault {
public:
    SecurityVault() noexcept = default;
    ~SecurityVault() noexcept;

    SecurityVault(const SecurityVault&) = delete;
    SecurityVault& operator=(const SecurityVault&) = delete;

    void set_workspace_dir(const std::string& workspace_dir) noexcept;
    int32_t unlock_with_master(const uint8_t* master_key_32b) noexcept;
    void lock() noexcept;
    bool is_unlocked() const noexcept;

    int32_t store(const char* key_name, const uint8_t* secret_bytes, size_t secret_len) noexcept;
    int32_t list_keys_json(char* out_json_keys, size_t buf_len) const noexcept;
    int32_t delete_key(const char* key_name) noexcept;

    // Zero-exposure proxy substitution: replaces {{VAULT:key_name}} inside outbound buffer
    bool resolve_and_inject(std::string* io_outbound_buffer,
                            std::vector<std::string>* out_injected_secrets) const noexcept;
    static void scrub_secrets_from_response(std::string* io_response,
                                            const std::vector<std::string>& injected_secrets) noexcept;

private:
    bool save_vault_locked() const noexcept;
    bool load_vault_locked() noexcept;

    struct CipherBlob {
        uint8_t nonce[24]{};
        std::vector<uint8_t> ciphertext;
    };

    mutable std::mutex mutex_;
    std::string vault_path_;
    uint8_t* master_key_ = nullptr; // sodium_mlock()-pinned 32-byte key
    bool unlocked_ = false;
    std::unordered_map<std::string, CipherBlob> entries_;
};

} // namespace izanami
