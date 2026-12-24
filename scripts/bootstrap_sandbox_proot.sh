#!/usr/bin/env bash
set -euo pipefail

export DEBIAN_FRONTEND=noninteractive
WORKSPACE_DIR="${IZANAMI_WORKSPACE:-/shared/workspace}"
IPC_DIR="${IZANAMI_IPC:-/shared/ipc}"

mkdir -p "${WORKSPACE_DIR}/projects" "${WORKSPACE_DIR}/plugins" "${IPC_DIR}"

echo "[izanami-bootstrap] Detecting distro package manager..."
if command -v apt-get >/dev/null 2>&1; then
    apt-get update -y
    apt-get install -y --no-install-recommends \
        ca-certificates curl wget pkg-config build-essential \
        clang llvm lld cmake ninja-build git \
        libsymengine-dev libeigen3-dev libgsl-dev \
        libcapstone-dev libunicorn-dev libkeystone-dev \
        radare2 rizin gdb-multiarch \
        openjdk-21-jre-headless jadx apktool \
        python3 python3-pip python3-sympy python3-scipy \
        nodejs npm cargo rustc \
        tshark || true
elif command -v apk >/dev/null 2>&1; then
    apk update
    apk add --no-cache \
        ca-certificates curl wget pkgconfig build-base \
        clang llvm lld cmake ninja git \
        eigen-dev gsl-dev capstone-dev unicorn-dev \
        radare2 gdb openjdk21-jre \
        python3 py3-pip nodejs npm cargo rust \
        tshark || true
elif command -v pacman >/dev/null 2>&1; then
    pacman -Syu --noconfirm \
        base-devel clang llvm lld cmake ninja git \
        eigen gsl capstone unicorn keystone \
        radare2 rizin gdb jre21-openjdk \
        python python-sympy python-scipy \
        nodejs npm rust wireshark-cli || true
fi

if command -v npm >/dev/null 2>&1; then
    echo "[izanami-bootstrap] Checking optional code-server / VSCodroid & rea-agents..."
    if ! command -v code-server >/dev/null 2>&1; then
        curl -fsSL https://code-server.dev/install.sh | sh || true
    fi
fi

if [ -f "${WORKSPACE_DIR}/native/daemon/izanami_verifierd.cpp" ]; then
    echo "[izanami-bootstrap] Building izanami_verifierd daemon..."
    cmake -S "${WORKSPACE_DIR}" -B "${WORKSPACE_DIR}/build-daemon" \
        -DIZANAMI_BUILD_DAEMON=ON -DCMAKE_BUILD_TYPE=Release
    cmake --build "${WORKSPACE_DIR}/build-daemon" --target izanami_verifierd -j"$(nproc)"
fi

echo "[izanami-bootstrap] Sandbox environment ready."
