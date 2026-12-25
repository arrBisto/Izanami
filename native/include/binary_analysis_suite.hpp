#pragma once
#include "izanami_c_abi.h"
#include "swarm_scratchpad.hpp"
#include <cstddef>
#include <cstdint>
#include <string>

namespace izanami {

class BinaryAnalysisSuite {
public:
    explicit BinaryAnalysisSuite(SwarmScratchPad& scratchpad) noexcept;
    ~BinaryAnalysisSuite() noexcept = default;

    BinaryAnalysisSuite(const BinaryAnalysisSuite&) = delete;
    BinaryAnalysisSuite& operator=(const BinaryAnalysisSuite&) = delete;

    void set_workspace_dir(const std::string& workspace_dir) noexcept;

    int32_t diff_and_symbols(const char* bin_a_path,
                             const char* bin_b_path,
                             char* out_diff_json,
                             size_t buf_len) const noexcept;

    int32_t trace_execution(const char* target_bin_path,
                            const char* args_str,
                            char* out_trace_json,
                            size_t buf_len) const noexcept;

    int32_t pcap_to_cpp_struct(const char* pcap_path,
                               char* out_cpp_header,
                               size_t buf_len) const noexcept;

private:
    SwarmScratchPad& scratchpad_;
    std::string workspace_dir_;
};

} // namespace izanami
