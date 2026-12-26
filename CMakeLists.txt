cmake_minimum_required(VERSION 3.22)
project(izanami LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

option(IZANAMI_BUILD_DAEMON "Build standalone Linux/proot izanami_verifierd daemon" OFF)

if(ANDROID AND (CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a" OR ANDROID_ABI STREQUAL "arm64-v8a"))
    add_compile_options(-march=armv8.2-a+dotprod+fp16 -O3 -fvisibility=hidden)
endif()

include(FetchContent)

FetchContent_Declare(cordis_cpp
    GIT_REPOSITORY https://github.com/arrBisto/Cordis-cpp.git
    GIT_TAG main
)
set(CORDIS_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(CORDIS_BUILD_SHARED OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(cordis_cpp)

FetchContent_Declare(apocrypha_cpp
    GIT_REPOSITORY https://github.com/arrBisto/apocrypha-cpp.git
    GIT_TAG main
)
set(APOCRYPHA_BUILD_DAEMON OFF CACHE BOOL "" FORCE)
set(APOCRYPHA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(APOCRYPHA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(apocrypha_cpp)

FetchContent_Declare(llama_cpp
    GIT_REPOSITORY https://github.com/ggml-org/llama.cpp.git
    GIT_TAG master
)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN ON CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(llama_cpp)

FetchContent_Declare(stable_diffusion_cpp
    GIT_REPOSITORY https://github.com/leejet/stable-diffusion.cpp.git
    GIT_TAG master
)
set(SD_VULKAN ON CACHE BOOL "" FORCE)
set(SD_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(stable_diffusion_cpp)

FetchContent_Declare(eigen
    GIT_REPOSITORY https://gitlab.com/libeigen/eigen.git
    GIT_TAG 3.4.0
)
set(EIGEN_BUILD_DOC OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(eigen)

FetchContent_Declare(mbedtls
    GIT_REPOSITORY https://github.com/Mbed-TLS/mbedtls.git
    GIT_TAG v3.6.2
)
set(ENABLE_TESTING OFF CACHE BOOL "" FORCE)
set(ENABLE_PROGRAMS OFF CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(mbedtls)

FetchContent_Declare(curl
    GIT_REPOSITORY https://github.com/curl/curl.git
    GIT_TAG curl-8_11_1
)
set(BUILD_CURL_EXE OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(CURL_USE_MBEDTLS ON CACHE BOOL "" FORCE)
set(CURL_USE_OPENSSL OFF CACHE BOOL "" FORCE)
set(HTTP_ONLY ON CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(curl)

FetchContent_Declare(libsodium_cmake
    GIT_REPOSITORY https://github.com/robinlinden/libsodium-cmake.git
    GIT_TAG master
)
set(SODIUM_DISABLE_TESTS ON CACHE BOOL "" FORCE)
FetchContent_MakeAvailable(libsodium_cmake)

FetchContent_Declare(miniz
    GIT_REPOSITORY https://github.com/richgel999/miniz.git
    GIT_TAG 3.0.2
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

target_link_libraries(izanami_core PRIVATE
    cordis::cordis-cpp
    apocrypha
    llama
    mtmd
    stable-diffusion
    Eigen3::Eigen
    sodium
    miniz
    libcurl
    mbedtls
    mbedx509
    mbedcrypto
    log
    android
    jnigraphics
    dl
    pthread
)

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
