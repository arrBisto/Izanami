cmake_minimum_required(VERSION 3.28)
project(izanami LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

option(IZANAMI_BUILD_DAEMON "Build standalone Linux/proot izanami_verifierd daemon" OFF)
option(IZANAMI_WITH_STABLE_DIFFUSION "Fetch and build stable-diffusion.cpp (opt-in)" OFF)

# Link all dependencies statically with -fPIC into libizanami_core.so so no unbundled .so files are missing at runtime
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

if(ANDROID)
    # Allow host shader generators/tools (e.g. glslc, vulkan-shaders-gen) to resolve while libraries/headers stay in the NDK sysroot
    set(CMAKE_FIND_ROOT_PATH_MODE_PROGRAM BOTH)
    if(CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a" OR ANDROID_ABI STREQUAL "arm64-v8a")
        add_compile_options(-march=armv8.2-a+dotprod+fp16 -O3 -fvisibility=hidden)
        # Prevent libopus (if pulled by any subproject) from failing cross-compile on RTCD checks; NEON is mandatory on arm64-v8a
        set(OPUS_PRESUME_NEON ON CACHE BOOL "" FORCE)
        set(OPUS_MAY_HAVE_NEON OFF CACHE BOOL "" FORCE)
        set(OPUS_DISABLE_INTRINSICS OFF CACHE BOOL "" FORCE)
    endif()
endif()

set(IZANAMI_CMAKE_SHIMS "${CMAKE_BINARY_DIR}/izanami_cmake_shims")
file(MAKE_DIRECTORY "${IZANAMI_CMAKE_SHIMS}/ggml" "${IZANAMI_CMAKE_SHIMS}/mbedtls")

include(FetchContent)

FetchContent_Declare(cordis_cpp
    GIT_REPOSITORY https://github.com/arrBisto/Cordis-cpp.git
    GIT_TAG main
    EXCLUDE_FROM_ALL
)
set(CORDIS_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(CORDIS_BUILD_SHARED OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(cordis_cpp)

FetchContent_Declare(apocrypha_cpp
    GIT_REPOSITORY https://github.com/arrBisto/apocrypha-cpp.git
    GIT_TAG main
    EXCLUDE_FROM_ALL
)
set(APOCRYPHA_BUILD_DAEMON OFF CACHE BOOL "" FORCE)
set(APOCRYPHA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(APOCRYPHA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(apocrypha_cpp)

if(ANDROID)
    # Android NDK ships C-only vulkan/vulkan.h (no vulkan/vulkan.hpp). Fetch modern Khronos
    # Vulkan-Headers so ggml-vulkan gets matching vulkan.hpp + vulkan.h + vulkan_core.h.
    find_library(IZANAMI_ANDROID_VULKAN_LIB vulkan)
    if(IZANAMI_ANDROID_VULKAN_LIB)
        set(Vulkan_LIBRARY "${IZANAMI_ANDROID_VULKAN_LIB}" CACHE FILEPATH "" FORCE)
        set(Vulkan_LIBRARIES "${IZANAMI_ANDROID_VULKAN_LIB}" CACHE STRING "" FORCE)
    endif()
    FetchContent_Declare(vulkan_headers
        GIT_REPOSITORY https://github.com/KhronosGroup/Vulkan-Headers.git
        GIT_TAG v1.4.370
        GIT_SHALLOW TRUE
        EXCLUDE_FROM_ALL
    )
    set(VULKAN_HEADERS_ENABLE_TESTS OFF CACHE BOOL "" FORCE)
    set(VULKAN_HEADERS_ENABLE_INSTALL OFF CACHE BOOL "" FORCE)
    set(VULKAN_HEADERS_ENABLE_MODULE OFF CACHE BOOL "" FORCE)
    FetchContent_MakeAvailable(vulkan_headers)
    set(Vulkan_INCLUDE_DIR "${vulkan_headers_SOURCE_DIR}/include" CACHE PATH "" FORCE)
    set(Vulkan_INCLUDE_DIRS "${vulkan_headers_SOURCE_DIR}/include" CACHE PATH "" FORCE)
endif()

FetchContent_Declare(llama_cpp
    GIT_REPOSITORY https://github.com/ggml-org/llama.cpp.git
    GIT_TAG master
    EXCLUDE_FROM_ALL
)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_MTMD OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN ON CACHE BOOL "" FORCE)
set(GGML_VULKAN_RUN_TESTS OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(llama_cpp)

if(ANDROID AND TARGET ggml-vulkan AND DEFINED vulkan_headers_SOURCE_DIR)
    target_include_directories(ggml-vulkan SYSTEM BEFORE PRIVATE "${vulkan_headers_SOURCE_DIR}/include")
endif()

if(IZANAMI_WITH_STABLE_DIFFUSION)
    # Reuse llama.cpp's ggml target inside stable-diffusion.cpp to prevent duplicate target collisions
    file(WRITE "${IZANAMI_CMAKE_SHIMS}/ggml/ggmlConfig.cmake"
"set(ggml_FOUND TRUE)
set(GGML_FOUND TRUE)
set(ggml_VERSION \"0.9.0\")
set(GGML_VERSION \"0.9.0\")
if(TARGET ggml)
    set(GGML_LIBRARIES ggml)
    set(ggml_LIBRARIES ggml)
endif()
if(EXISTS \"${llama_cpp_SOURCE_DIR}/ggml/include\")
    set(GGML_INCLUDE_DIRS \"${llama_cpp_SOURCE_DIR}/ggml/include\")
    set(ggml_INCLUDE_DIRS \"${llama_cpp_SOURCE_DIR}/ggml/include\")
endif()
")

    FetchContent_Declare(stable_diffusion_cpp
        GIT_REPOSITORY https://github.com/leejet/stable-diffusion.cpp.git
        GIT_TAG master
        EXCLUDE_FROM_ALL
    )
    set(SD_VULKAN ON CACHE BOOL "" FORCE)
    set(SD_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(SD_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(SD_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    set(SD_BUILD_PCH OFF CACHE BOOL "" FORCE)
    set(SD_OPENSSL OFF CACHE BOOL "" FORCE)
    set(SD_WEBP OFF CACHE BOOL "" FORCE)
    set(SD_WEBM OFF CACHE BOOL "" FORCE)
    set(SD_OPUS OFF CACHE BOOL "" FORCE)
    set(SD_USE_SYSTEM_GGML ON CACHE BOOL "" FORCE)
    set(SD_USE_UPSTREAM_GGML ON CACHE BOOL "" FORCE)
    set(SD_GGML_SOURCE_DIR "${llama_cpp_SOURCE_DIR}/ggml" CACHE PATH "" FORCE)
    set(ggml_DIR "${IZANAMI_CMAKE_SHIMS}/ggml" CACHE PATH "" FORCE)
    FetchContent_MakeAvailable(stable_diffusion_cpp)
endif()

FetchContent_Declare(eigen
    GIT_REPOSITORY https://gitlab.com/libeigen/eigen.git
    GIT_TAG 3.4.0
    EXCLUDE_FROM_ALL
)
set(EIGEN_BUILD_SPBENCH OFF CACHE BOOL "" FORCE)
set(EIGEN_BUILD_BTL OFF CACHE BOOL "" FORCE)
set(EIGEN_BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(EIGEN_BUILD_DOC OFF CACHE BOOL "" FORCE)
set(EIGEN_BUILD_DEMOS OFF CACHE BOOL "" FORCE)
set(EIGEN_BUILD_BLAS OFF CACHE BOOL "" FORCE)
set(EIGEN_BUILD_LAPACK OFF CACHE BOOL "" FORCE)
set(EIGEN_BUILD_PKGCONFIG OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(CMAKE_DISABLE_FIND_PACKAGE_Fortran TRUE CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(eigen)

FetchContent_Declare(mbedtls
    GIT_REPOSITORY https://github.com/Mbed-TLS/mbedtls.git
    GIT_TAG v3.6.2
    EXCLUDE_FROM_ALL
)
set(ENABLE_TESTING OFF CACHE BOOL "" FORCE)
set(ENABLE_PROGRAMS OFF CACHE BOOL "" FORCE)
set(MBEDTLS_FATAL_WARNINGS OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(mbedtls)

# Expose FetchContent-built mbedtls targets so curl's FindMbedTLS.cmake resolves them without system packages
file(WRITE "${IZANAMI_CMAKE_SHIMS}/mbedtls/MbedTLSConfig.cmake"
"set(MbedTLS_FOUND TRUE)
set(MBEDTLS_FOUND TRUE)
set(MbedTLS_VERSION \"3.6.2\")
set(MBEDTLS_VERSION \"3.6.2\")
set(MBEDTLS_INCLUDE_DIR \"${mbedtls_SOURCE_DIR}/include\")
set(MBEDTLS_INCLUDE_DIRS \"${mbedtls_SOURCE_DIR}/include\")
set(MBEDTLS_LIBRARY mbedtls)
set(MBEDX509_LIBRARY mbedx509)
set(MBEDCRYPTO_LIBRARY mbedcrypto)
set(MBEDTLS_LIBRARIES mbedtls mbedx509 mbedcrypto)
if(TARGET mbedtls AND NOT TARGET MbedTLS::mbedtls)
    add_library(MbedTLS::mbedtls ALIAS mbedtls)
endif()
if(TARGET mbedx509 AND NOT TARGET MbedTLS::mbedx509)
    add_library(MbedTLS::mbedx509 ALIAS mbedx509)
endif()
if(TARGET mbedcrypto AND NOT TARGET MbedTLS::mbedcrypto)
    add_library(MbedTLS::mbedcrypto ALIAS mbedcrypto)
endif()
")

FetchContent_Declare(curl
    GIT_REPOSITORY https://github.com/curl/curl.git
    GIT_TAG curl-8_11_1
    EXCLUDE_FROM_ALL
)
set(BUILD_CURL_EXE OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(CURL_DISABLE_INSTALL ON CACHE BOOL "" FORCE)
set(CURL_ENABLE_EXPORT_TARGET OFF CACHE BOOL "" FORCE)
set(CURL_DISABLE_TESTS ON CACHE BOOL "" FORCE)
set(ENABLE_CURL_MANUAL OFF CACHE BOOL "" FORCE)
set(CURL_ENABLE_SSL ON CACHE BOOL "" FORCE)
set(CURL_USE_MBEDTLS ON CACHE BOOL "" FORCE)
set(CURL_USE_OPENSSL OFF CACHE BOOL "" FORCE)
set(CURL_USE_CMAKECONFIG ON CACHE BOOL "" FORCE)
set(CURL_USE_PKGCONFIG OFF CACHE BOOL "" FORCE)
set(CURL_USE_LIBPSL OFF CACHE BOOL "" FORCE)
set(CURL_USE_LIBIDN2 OFF CACHE BOOL "" FORCE)
set(USE_LIBIDN2 OFF CACHE BOOL "" FORCE)
set(USE_NGHTTP2 OFF CACHE BOOL "" FORCE)
set(CURL_USE_LIBSSH2 OFF CACHE BOOL "" FORCE)
set(CURL_DISABLE_LDAP ON CACHE BOOL "" FORCE)
set(CURL_ZLIB OFF CACHE BOOL "" FORCE)
set(CURL_BROTLI OFF CACHE BOOL "" FORCE)
set(CURL_ZSTD OFF CACHE BOOL "" FORCE)
set(HTTP_ONLY ON CACHE BOOL "" FORCE)
set(MbedTLS_DIR "${IZANAMI_CMAKE_SHIMS}/mbedtls" CACHE PATH "" FORCE)
set(MBEDTLS_INCLUDE_DIR "${mbedtls_SOURCE_DIR}/include" CACHE PATH "" FORCE)
set(MBEDTLS_LIBRARY mbedtls CACHE STRING "" FORCE)
set(MBEDX509_LIBRARY mbedx509 CACHE STRING "" FORCE)
set(MBEDCRYPTO_LIBRARY mbedcrypto CACHE STRING "" FORCE)
FetchContent_MakeAvailable(curl)

FetchContent_Declare(libsodium_cmake
    GIT_REPOSITORY https://github.com/robinlinden/libsodium-cmake.git
    GIT_TAG master
    EXCLUDE_FROM_ALL
)
set(SODIUM_DISABLE_TESTS ON CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(libsodium_cmake)

FetchContent_Declare(miniz
    GIT_REPOSITORY https://github.com/richgel999/miniz.git
    GIT_TAG 3.0.2
    EXCLUDE_FROM_ALL
)
set(BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(AMALGAMATE_SOURCES OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(miniz)

# ONNX Runtime prebuilt arm64-v8a imported library if supplied via -DONNXRUNTIME_ROOT=...
if(DEFINED ONNXRUNTIME_ROOT AND EXISTS "${ONNXRUNTIME_ROOT}/lib/libonnxruntime.so")
    add_library(onnxruntime SHARED IMPORTED)
    set_target_properties(onnxruntime PROPERTIES
        IMPORTED_LOCATION "${ONNXRUNTIME_ROOT}/lib/libonnxruntime.so"
        INTERFACE_INCLUDE_DIRECTORIES "${ONNXRUNTIME_ROOT}/include"
    )
    set(IZANAMI_HAVE_ONNX ON)
else()
    set(IZANAMI_HAVE_ONNX OFF)
endif()

add_library(izanami_core SHARED
    native/src/izanami_c_abi.cpp
    native/src/exclusive_scheduler.cpp
    native/src/model_scanner.cpp
    native/src/soul_matrix.cpp
    native/src/brain_local.cpp
    native/src/reflex_a11y.cpp
    native/src/memory_arenas.cpp
    native/src/gotcha_guard.cpp
    native/src/swarm_scratchpad.cpp
    native/src/hippocampus_engine.cpp
    native/src/rag_indexer.cpp
    native/src/blackbox_recorder.cpp
    native/src/voice_pipeline.cpp
    native/src/lipsync_analyzer.cpp
    native/src/avatar_alpha_keyer.cpp
    native/src/security_vault.cpp
    native/src/brain_remote.cpp
    native/src/stem_math_engine.cpp
    native/src/game_vision_reflex.cpp
    native/src/verifier_ipc_bridge.cpp
    native/src/reverse_craft_bridge.cpp
    native/src/plugin_forge.cpp
    native/src/self_controller.cpp
    native/src/creative_cli_bridge.cpp
    native/src/image_gen_plugin.cpp
    native/src/vector_stroke_engine.cpp
    native/src/browser_agent_bridge.cpp
    native/src/cli_anything_bridge.cpp
    native/src/research_scaler.cpp
    native/src/asset_library.cpp
    native/src/code_auditor.cpp
    native/src/cpp_lib_manager.cpp
    native/src/spsc_gesture_ring.cpp
    native/src/archive_zip_engine.cpp
    native/src/offline_apk_builder.cpp
    native/src/binary_analysis_suite.cpp
    native/src/game_roi_telemetry.cpp
    native/src/procedural_media_dsp.cpp
    native/src/polygon_transpiler.cpp
)

target_include_directories(izanami_core PUBLIC native/include)
target_compile_definitions(izanami_core PRIVATE IZANAMI_HAS_LLAMA=1 IZANAMI_WITH_CURL=1)
target_compile_options(izanami_core PRIVATE -fno-exceptions -fno-rtti -Wall -Wextra)

find_package(Threads REQUIRED)

if(TARGET CURL::libcurl)
    target_link_libraries(izanami_core PRIVATE CURL::libcurl)
elseif(TARGET libcurl)
    target_link_libraries(izanami_core PRIVATE libcurl)
endif()

target_link_libraries(izanami_core PRIVATE
    llama
    sodium
    miniz
    mbedtls
    mbedx509
    mbedcrypto
    log
    android
    jnigraphics
    dl
    Threads::Threads
)

if(ANDROID)
    find_library(IZANAMI_VULKAN_LIB vulkan)
    if(IZANAMI_VULKAN_LIB)
        target_link_libraries(izanami_core PRIVATE ${IZANAMI_VULKAN_LIB})
    endif()
endif()

if(TARGET cordis::cordis-cpp)
    target_link_libraries(izanami_core PRIVATE cordis::cordis-cpp)
endif()
if(TARGET apocrypha)
    target_link_libraries(izanami_core PRIVATE apocrypha)
endif()
if(TARGET mtmd)
    target_link_libraries(izanami_core PRIVATE mtmd)
endif()
if(IZANAMI_WITH_STABLE_DIFFUSION AND TARGET stable-diffusion)
    target_link_libraries(izanami_core PRIVATE stable-diffusion)
endif()
if(TARGET Eigen3::Eigen)
    target_link_libraries(izanami_core PRIVATE Eigen3::Eigen)
endif()

if(IZANAMI_HAVE_ONNX)
    target_link_libraries(izanami_core PRIVATE onnxruntime)
    target_compile_definitions(izanami_core PRIVATE IZANAMI_WITH_ONNXRUNTIME=1)
endif()

# Optional arbitrary-precision MPFR/GMP and tree-sitter linking when available on target sysroot
find_library(IZANAMI_MPFR_LIB mpfr)
find_library(IZANAMI_GMP_LIB gmp)
if(IZANAMI_MPFR_LIB AND IZANAMI_GMP_LIB)
    target_link_libraries(izanami_core PRIVATE ${IZANAMI_MPFR_LIB} ${IZANAMI_GMP_LIB})
    target_compile_definitions(izanami_core PRIVATE IZANAMI_WITH_MPFR=1)
endif()

find_library(IZANAMI_TREESITTER_LIB tree-sitter)
if(IZANAMI_TREESITTER_LIB)
    target_link_libraries(izanami_core PRIVATE ${IZANAMI_TREESITTER_LIB})
    target_compile_definitions(izanami_core PRIVATE IZANAMI_WITH_TREE_SITTER=1)
endif()

if(IZANAMI_BUILD_DAEMON)
    find_package(PkgConfig REQUIRED)
    pkg_check_modules(CAPSTONE REQUIRED capstone)
    pkg_check_modules(KEYSTONE REQUIRED keystone)
    pkg_check_modules(UNICORN REQUIRED unicorn)
    find_package(SymEngine REQUIRED)

    add_executable(izanami_verifierd
        native/daemon/izanami_verifierd.cpp
    )
    target_include_directories(izanami_verifierd PRIVATE
        native/include
        ${CAPSTONE_INCLUDE_DIRS}
        ${KEYSTONE_INCLUDE_DIRS}
        ${UNICORN_INCLUDE_DIRS}
        ${SYMENGINE_INCLUDE_DIRS}
    )
    target_compile_options(izanami_verifierd PRIVATE -fno-exceptions -fno-rtti -Wall -Wextra -O3)
    target_link_libraries(izanami_verifierd PRIVATE
        ${CAPSTONE_LIBRARIES}
        ${KEYSTONE_LIBRARIES}
        ${UNICORN_LIBRARIES}
        ${SYMENGINE_LIBRARIES}
        pthread
    )
    find_library(IZANAMI_DAEMON_MPFR mpfr)
    find_library(IZANAMI_DAEMON_GMP gmp)
    if(IZANAMI_DAEMON_MPFR AND IZANAMI_DAEMON_GMP)
        target_link_libraries(izanami_verifierd PRIVATE ${IZANAMI_DAEMON_MPFR} ${IZANAMI_DAEMON_GMP})
        target_compile_definitions(izanami_verifierd PRIVATE IZANAMI_WITH_MPFR=1)
    endif()
    find_library(IZANAMI_DAEMON_GINAC ginac)
    if(IZANAMI_DAEMON_GINAC)
        target_link_libraries(izanami_verifierd PRIVATE ${IZANAMI_DAEMON_GINAC})
        target_compile_definitions(izanami_verifierd PRIVATE IZANAMI_WITH_GINAC=1)
    endif()
endif()
