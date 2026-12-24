#!/usr/bin/env bash
set -euo pipefail

export DEBIAN_FRONTEND=noninteractive
WORKSPACE_DIR="${IZANAMI_WORKSPACE:-/shared/workspace}"
IPC_DIR="${IZANAMI_IPC:-/shared/ipc}"

mkdir -p "${WORKSPACE_DIR}/projects" "${WORKSPACE_DIR}/plugins" "${WORKSPACE_DIR}/renders" "${WORKSPACE_DIR}/exports" "${IPC_DIR}"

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
        tshark blender godot3 || true
elif command -v apk >/dev/null 2>&1; then
    apk update
    apk add --no-cache \
        ca-certificates curl wget pkgconfig build-base \
        clang llvm lld cmake ninja git \
        eigen-dev gsl-dev capstone-dev unicorn-dev \
        radare2 gdb openjdk21-jre \
        python3 py3-pip nodejs npm cargo rust \
        tshark blender || true
elif command -v pacman >/dev/null 2>&1; then
    pacman -Syu --noconfirm \
        base-devel clang llvm lld cmake ninja git \
        eigen gsl capstone unicorn keystone \
        radare2 rizin gdb jre21-openjdk \
        python python-sympy python-scipy \
        nodejs npm rust wireshark-cli blender godot || true
fi

# Provision ARM64 headless Godot 4 CLI binary when not already installed
if ! command -v godot4 >/dev/null 2>&1 && ! command -v godot >/dev/null 2>&1; then
    GODOT_VER="4.3-stable"
    GODOT_ZIP="Godot_v${GODOT_VER}_linux.arm64.zip"
    GODOT_URL="https://github.com/godotengine/godot/releases/download/${GODOT_VER}/${GODOT_ZIP}"
    echo "[izanami-bootstrap] Installing headless Godot ${GODOT_VER} arm64..."
    if command -v curl >/dev/null 2>&1 && command -v unzip >/dev/null 2>&1; then
        TMP_DIR="$(mktemp -d)"
        if curl -fsSL "${GODOT_URL}" -o "${TMP_DIR}/${GODOT_ZIP}"; then
            unzip -oq "${TMP_DIR}/${GODOT_ZIP}" -d /usr/local/bin/ && \
            ln -sf "/usr/local/bin/Godot_v${GODOT_VER}_linux.arm64" /usr/local/bin/godot4 && \
            ln -sf /usr/local/bin/godot4 /usr/local/bin/godot && \
            chmod +x "/usr/local/bin/Godot_v${GODOT_VER}_linux.arm64" || true
        fi
        rm -rf "${TMP_DIR}"
    fi
fi

# Create reusable Blender bpy helper template for autonomous scene generation
if [ ! -f "${WORKSPACE_DIR}/projects/bpy_scene_helper.py" ]; then
    cat > "${WORKSPACE_DIR}/projects/bpy_scene_helper.py" <<'PYEOF'
import math
import sys

def reset_and_setup_camera(bpy, cam_loc=(4.0, -4.0, 3.0), target=(0.0, 0.0, 0.8)):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    cam_data = bpy.data.cameras.new("MainCamera")
    cam_obj = bpy.data.objects.new("MainCamera", cam_data)
    bpy.context.collection.objects.link(cam_obj)
    cam_obj.location = cam_loc
    direction = [target[i] - cam_loc[i] for i in range(3)]
    yaw = math.atan2(direction[1], direction[0]) - math.pi / 2.0
    dist_xy = math.sqrt(direction[0] ** 2 + direction[1] ** 2)
    pitch = math.pi / 2.0 + math.atan2(direction[2], dist_xy)
    cam_obj.rotation_euler = (pitch, 0.0, yaw)
    bpy.context.scene.camera = cam_obj
    bpy.context.scene.render.engine = "CYCLES"
    bpy.context.scene.cycles.device = "CPU"
    bpy.context.scene.cycles.samples = 16
    return cam_obj

def add_area_light(bpy, name="KeyLight", loc=(3.0, -2.0, 4.0), energy=200.0, color=(0.0, 1.0, 0.55)):
    light_data = bpy.data.lights.new(name=name, type="AREA")
    light_data.energy = energy
    light_data.color = color
    light_obj = bpy.data.objects.new(name=name, object_data=light_data)
    bpy.context.collection.objects.link(light_obj)
    light_obj.location = loc
    return light_obj
PYEOF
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

echo "[izanami-bootstrap] Sandbox environment ready (ARM64 Compilation, 3D Rendering & Verification)."
