#!/usr/bin/env bash
set -euo pipefail

export DEBIAN_FRONTEND=noninteractive
WORKSPACE_DIR="${IZANAMI_WORKSPACE:-/shared/workspace}"
IPC_DIR="${IZANAMI_IPC:-/shared/ipc}"

mkdir -p "${WORKSPACE_DIR}/projects" "${WORKSPACE_DIR}/plugins" "${WORKSPACE_DIR}/renders" "${WORKSPACE_DIR}/exports" "${WORKSPACE_DIR}/arenas/assets" "${WORKSPACE_DIR}/rules" "${WORKSPACE_DIR}/.ccache" "${WORKSPACE_DIR}/libs" "${IPC_DIR}"

export CCACHE_DIR="${WORKSPACE_DIR}/.ccache"
export CCACHE_MAXSIZE="2G"
export CMAKE_GENERATOR="Ninja"
export CMAKE_BUILD_PARALLEL_LEVEL="${CMAKE_BUILD_PARALLEL_LEVEL:-8}"

echo "[izanami-bootstrap] Detecting distro package manager..."
if command -v apt-get >/dev/null 2>&1; then
    apt-get update -y
    apt-get install -y --no-install-recommends \
        ca-certificates curl wget pkg-config build-essential ccache \
        clang clang-tidy cppcheck llvm lld cmake ninja-build git \
        libsymengine-dev libeigen3-dev libgsl-dev \
        libmpfr-dev libgmp-dev libginac-dev libtree-sitter-dev \
        libcapstone-dev libunicorn-dev libkeystone-dev \
        radare2 rizin gdb-multiarch \
        openjdk-21-jre-headless jadx apktool golang-go \
        python3 python3-pip python3-click python3-sympy python3-scipy \
        nodejs npm cargo rustc \
        tshark blender godot3 zip unzip sox strace ltrace binutils || true
elif command -v apk >/dev/null 2>&1; then
    apk update
    apk add --no-cache \
        ca-certificates curl wget pkgconfig build-base ccache \
        clang clang-extra-tools cppcheck llvm lld cmake ninja git \
        eigen-dev gsl-dev mpfr-dev gmp-dev tree-sitter-dev capstone-dev unicorn-dev \
        radare2 gdb openjdk21-jre go \
        python3 py3-pip py3-click nodejs npm cargo rust \
        tshark blender zip unzip sox strace ltrace binutils || true
elif command -v pacman >/dev/null 2>&1; then
    pacman -Syu --noconfirm \
        base-devel ccache clang cppcheck llvm lld cmake ninja git \
        eigen gsl mpfr gmp ginac tree-sitter capstone unicorn keystone \
        radare2 rizin gdb jre21-openjdk go \
        python python-pip python-click python-sympy python-scipy \
        nodejs npm rust wireshark-cli blender godot zip unzip sox strace ltrace binutils || true
fi

# Provision HKUDS/CLI-Anything and cli-anything-hub inside the isolated proot sandbox
if command -v pip3 >/dev/null 2>&1 || command -v pip >/dev/null 2>&1; then
    PIP_BIN="$(command -v pip3 || command -v pip)"
    echo "[izanami-bootstrap] Installing cli-anything-hub and semgrep..."
    "${PIP_BIN}" install --break-system-packages --upgrade cli-anything-hub click semgrep || \
    "${PIP_BIN}" install --upgrade cli-anything-hub click semgrep || true
fi

if [ ! -d /opt/CLI-Anything ]; then
    echo "[izanami-bootstrap] Cloning HKUDS/CLI-Anything into /opt/CLI-Anything..."
    git clone --depth 1 https://github.com/HKUDS/CLI-Anything.git /opt/CLI-Anything || true
fi

# Provision reviewdog and detekt CLI for unified deterministic code auditing
if ! command -v reviewdog >/dev/null 2>&1 && command -v curl >/dev/null 2>&1; then
    echo "[izanami-bootstrap] Installing reviewdog..."
    curl -sfL https://raw.githubusercontent.com/reviewdog/reviewdog/master/install.sh | sh -s -- -b /usr/local/bin || true
fi

if ! command -v detekt >/dev/null 2>&1 && command -v curl >/dev/null 2>&1; then
    DETEKT_VER="1.23.7"
    echo "[izanami-bootstrap] Installing detekt CLI ${DETEKT_VER}..."
    curl -fsSL "https://github.com/detekt/detekt/releases/download/v${DETEKT_VER}/detekt-cli-${DETEKT_VER}-all.jar" \
        -o /usr/local/lib/detekt-cli.jar && \
    printf '#!/usr/bin/env sh\nexec java -jar /usr/local/lib/detekt-cli.jar "$@"\n' > /usr/local/bin/detekt && \
    chmod +x /usr/local/bin/detekt || true
fi

# Write custom Semgrep / ECC AgentShield rules
if [ ! -f "${WORKSPACE_DIR}/rules/izanami_agentshield.yml" ]; then
    cat > "${WORKSPACE_DIR}/rules/izanami_agentshield.yml" <<'YMLEOF'
rules:
  - id: izanami-no-vault-leak
    patterns:
      - pattern-regex: "\{\{VAULT:[A-Za-z0-9_.-]+\}\}"
    message: "Unresolved {{VAULT:...}} secret placeholder detected in source or outbound payload."
    severity: ERROR
    languages: [generic]
  - id: izanami-no-cpp-exceptions
    pattern-regex: "\\b(throw|try|catch|dynamic_cast|typeid)\\b"
    message: "Izanami C++20 contract forbids exceptions and RTTI (-fno-exceptions -fno-rtti)."
    severity: ERROR
    languages: [cpp]
  - id: izanami-no-hardcoded-api-key
    pattern-regex: "(sk-[A-Za-z0-9]{20,}|AIza[0-9A-Za-z_-]{30,}|ghp_[A-Za-z0-9]{30,})"
    message: "Potential hardcoded API credential detected; move it into the Zero-Knowledge Vault."
    severity: ERROR
    languages: [generic]
YMLEOF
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
    echo "[izanami-bootstrap] Provisioning tree-sitter-cli, typescript & optional code-server..."
    npm install -g tree-sitter-cli typescript || true
    if ! command -v code-server >/dev/null 2>&1; then
        curl -fsSL https://code-server.dev/install.sh | sh || true
    fi
fi

# Configure persistent fast build profile (ccache + lld + ninja -j8)
cat > /etc/profile.d/izanami_speed.sh <<'PROFEOF'
export CCACHE_DIR="${IZANAMI_WORKSPACE:-/shared/workspace}/.ccache"
export CCACHE_MAXSIZE="2G"
export CMAKE_GENERATOR="Ninja"
export CMAKE_C_COMPILER_LAUNCHER="ccache"
export CMAKE_CXX_COMPILER_LAUNCHER="ccache"
export CMAKE_EXE_LINKER_FLAGS="-fuse-ld=lld"
export CMAKE_SHARED_LINKER_FLAGS="-fuse-ld=lld"
export NINJA_STATUS="[%f/%t %es] "
alias ninja8="ninja -j8"
PROFEOF
chmod 644 /etc/profile.d/izanami_speed.sh

# Create persistent warm AF_UNIX worker daemon to eliminate proot cold-start latency
cat > /usr/local/bin/izanami_worker_daemon.py <<'DAEMONEOF'
#!/usr/bin/env python3
import json
import os
import signal
import socket
import subprocess
import sys

SOCK_PATH = os.environ.get("IZANAMI_WORKER_SOCK", "/shared/ipc/izanami_worker.sock")
WORKSPACE = os.environ.get("IZANAMI_WORKSPACE", "/shared/workspace")

if os.path.exists(SOCK_PATH):
    os.unlink(SOCK_PATH)

os.makedirs(os.path.dirname(SOCK_PATH), exist_ok=True)
srv = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
srv.bind(SOCK_PATH)
os.chmod(SOCK_PATH, 0o600)
srv.listen(8)

running = True
def _stop(_sig, _frame):
    global running
    running = False

signal.signal(signal.SIGTERM, _stop)
signal.signal(signal.SIGINT, _stop)

while running:
    try:
        conn, _ = srv.accept()
    except OSError:
        break
    with conn:
        raw = b""
        while b"\n" not in raw and len(raw) < 65536:
            chunk = conn.recv(4096)
            if not chunk:
                break
            raw += chunk
        line = raw.split(b"\n", 1)[0].decode("utf-8", errors="replace").strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except json.JSONDecodeError:
            conn.sendall(b'{"ok":false,"error":"invalid_json"}\n')
            continue
        op = req.get("op", "ping")
        if op == "ping":
            conn.sendall(b'{"ok":true,"status":"warm","build":"ninja -j8 + lld + ccache"}\n')
        elif op == "exec":
            argv = req.get("argv", [])
            if not isinstance(argv, list) or not argv or not all(isinstance(x, str) for x in argv):
                conn.sendall(b'{"ok":false,"error":"invalid_argv"}\n')
                continue
            env = os.environ.copy()
            env["CCACHE_DIR"] = os.path.join(WORKSPACE, ".ccache")
            proc = subprocess.run(argv, cwd=WORKSPACE, env=env, capture_output=True, text=True, timeout=600)
            resp = json.dumps({"ok": proc.returncode == 0, "rc": proc.returncode, "out": proc.stdout[-8192:] + proc.stderr[-4096:]})
            conn.sendall((resp + "\n").encode("utf-8"))
        elif op == "shutdown":
            conn.sendall(b'{"ok":true,"status":"stopping"}\n')
            running = False
        else:
            conn.sendall(b'{"ok":false,"error":"unknown_op"}\n')

srv.close()
if os.path.exists(SOCK_PATH):
    os.unlink(SOCK_PATH)
DAEMONEOF
chmod +x /usr/local/bin/izanami_worker_daemon.py

if command -v ccache >/dev/null 2>&1; then
    ccache --max-size=2G || true
fi

if [ -f "${WORKSPACE_DIR}/native/daemon/izanami_verifierd.cpp" ]; then
    echo "[izanami-bootstrap] Building izanami_verifierd daemon (Ninja -j8 + lld + ccache)..."
    cmake -G Ninja -S "${WORKSPACE_DIR}" -B "${WORKSPACE_DIR}/build-daemon" \
        -DIZANAMI_BUILD_DAEMON=ON -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_C_COMPILER_LAUNCHER=ccache -DCMAKE_CXX_COMPILER_LAUNCHER=ccache \
        -DCMAKE_EXE_LINKER_FLAGS="-fuse-ld=lld"
    cmake --build "${WORKSPACE_DIR}/build-daemon" --target izanami_verifierd -- -j8
fi

# Stage offline arm64 Android build-tools layout for zero-internet APK builds
OFFLINE_SDK_DIR="/opt/android-offline-sdk"
mkdir -p "${OFFLINE_SDK_DIR}/build-tools" \
         "${OFFLINE_SDK_DIR}/platforms/android-35" \
         "${OFFLINE_SDK_DIR}/godot-templates" \
         "${OFFLINE_SDK_DIR}/bin" \
         "${OFFLINE_SDK_DIR}/keystore"

if command -v apt-get >/dev/null 2>&1; then
    apt-get install -y --no-install-recommends aapt2 zipalign apksigner dalvik-exchange || true
fi

# Install build_apk_offline.sh into sandbox PATH when available
if [ -f "${WORKSPACE_DIR}/scripts/build_apk_offline.sh" ]; then
    install -m 0755 "${WORKSPACE_DIR}/scripts/build_apk_offline.sh" /usr/local/bin/build_apk_offline.sh
fi

# Verify cached Godot 4 Android export templates path
GODOT_TPL_DIR="${HOME}/.local/share/godot/export_templates/4.3.stable"
mkdir -p "${GODOT_TPL_DIR}"
if [ -f "${OFFLINE_SDK_DIR}/godot-templates/android_release.apk" ] && [ ! -f "${GODOT_TPL_DIR}/android_release.apk" ]; then
    ln -sf "${OFFLINE_SDK_DIR}/godot-templates/android_release.apk" "${GODOT_TPL_DIR}/android_release.apk"
fi
if [ -f "${OFFLINE_SDK_DIR}/godot-templates/android_debug.apk" ] && [ ! -f "${GODOT_TPL_DIR}/android_debug.apk" ]; then
    ln -sf "${OFFLINE_SDK_DIR}/godot-templates/android_debug.apk" "${GODOT_TPL_DIR}/android_debug.apk"
fi

echo "[izanami-bootstrap] Sandbox environment ready (Ninja -j8, lld, ccache, warm AF_UNIX worker, Offline APK SDK, RE/Trace, DSP & Archive tools)."
