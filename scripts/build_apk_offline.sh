#!/usr/bin/env bash
set -euo pipefail

# Offline arm64 APK compiler & signer for user-owned Godot & Android projects inside proot.
# Usage: build_apk_offline.sh <project_dir> <godot|android_native> <out_apk_path>

if [ "$#" -lt 3 ]; then
    echo "Usage: build_apk_offline.sh <project_dir> <godot|android_native> <out_apk_path>" >&2
    exit 1
fi

PROJECT_DIR="$1"
PROJECT_TYPE="$2"
OUT_APK="$3"

case "${PROJECT_TYPE}" in
    godot|android_native) ;;
    *)
        echo "[apk-offline] ERROR: Invalid project_type '${PROJECT_TYPE}'. Expected 'godot' or 'android_native'." >&2
        exit 2
        ;;
esac

case "${PROJECT_DIR}" in
    *..*) echo "[apk-offline] ERROR: Path traversal blocked in project_dir." >&2; exit 2 ;;
esac
case "${OUT_APK}" in
    *..*) echo "[apk-offline] ERROR: Path traversal blocked in out_apk_path." >&2; exit 2 ;;
esac

OFFLINE_SDK="${IZANAMI_OFFLINE_SDK:-/opt/android-offline-sdk}"
KEYSTORE_DIR="${OFFLINE_SDK}/keystore"
KEYSTORE_PATH="${IZANAMI_KEYSTORE_PATH:-${KEYSTORE_DIR}/izanami_local.jks}"
KEY_ALIAS="${IZANAMI_KEY_ALIAS:-izanami_dev}"
OUT_DIR="$(dirname "${OUT_APK}")"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "${WORK_DIR}"' EXIT

mkdir -p "${OUT_DIR}" "${KEYSTORE_DIR}"

ensure_local_keystore() {
    if [ -n "${IZANAMI_KEYSTORE_PASS:-}" ]; then
        KS_PASS="${IZANAMI_KEYSTORE_PASS}"
    elif [ -f "${KEYSTORE_DIR}/.ks_pass" ]; then
        KS_PASS="$(cat "${KEYSTORE_DIR}/.ks_pass")"
    else
        KS_PASS="$(head -c 24 /dev/urandom | od -An -tx1 | tr -d ' \n')"
        umask 077
        printf '%s' "${KS_PASS}" > "${KEYSTORE_DIR}/.ks_pass"
    fi

    if [ ! -f "${KEYSTORE_PATH}" ] && command -v keytool >/dev/null 2>&1; then
        echo "[apk-offline] Generating local signing keystore at ${KEYSTORE_PATH}..."
        keytool -genkeypair -v \
            -keystore "${KEYSTORE_PATH}" \
            -storepass "${KS_PASS}" \
            -keypass "${KS_PASS}" \
            -alias "${KEY_ALIAS}" \
            -keyalg RSA -keysize 2048 -validity 3650 \
            -dname "CN=Izanami Local Build,O=Local Workspace,C=US"
    fi
}

sign_and_align_apk() {
    local unsigned_apk="$1"
    local aligned_apk="${WORK_DIR}/aligned.apk"
    if command -v zipalign >/dev/null 2>&1; then
        echo "[apk-offline] Running zipalign -f 4..."
        zipalign -f -p 4 "${unsigned_apk}" "${aligned_apk}"
    else
        cp "${unsigned_apk}" "${aligned_apk}"
    fi

    ensure_local_keystore
    if command -v apksigner >/dev/null 2>&1 && [ -f "${KEYSTORE_PATH}" ]; then
        echo "[apk-offline] Signing APK with apksigner..."
        apksigner sign \
            --ks "${KEYSTORE_PATH}" \
            --ks-pass "pass:${KS_PASS}" \
            --ks-key-alias "${KEY_ALIAS}" \
            --key-pass "pass:${KS_PASS}" \
            --out "${OUT_APK}" \
            "${aligned_apk}"
        apksigner verify --print-certs "${OUT_APK}" || true
    else
        cp "${aligned_apk}" "${OUT_APK}"
        echo "[apk-offline] WARN: apksigner unavailable; copied unsigned aligned archive to ${OUT_APK}."
    fi
}

if [ "${PROJECT_TYPE}" = "godot" ]; then
    echo "[apk-offline] Pipeline: Offline Godot 4 Android Export"
    GODOT_BIN="$(command -v godot4 || command -v godot || true)"
    if [ -z "${GODOT_BIN}" ]; then
        echo "[apk-offline] ERROR: godot4 binary not installed inside sandbox." >&2
        exit 3
    fi
    RAW_APK="${WORK_DIR}/godot_unsigned.apk"
    "${GODOT_BIN}" --headless --path "${PROJECT_DIR}" --export-release "Android" "${RAW_APK}"
    sign_and_align_apk "${RAW_APK}"
    echo "[apk-offline] SUCCESS: ${OUT_APK}"
    exit 0
fi

# Offline Native C++20 / Android APK Pipeline
echo "[apk-offline] Pipeline: Offline Native C++20 / Android APK"
ANDROID_JAR="${OFFLINE_SDK}/platforms/android-35/android.jar"
RES_DIR="${PROJECT_DIR}/res"
MANIFEST="${PROJECT_DIR}/AndroidManifest.xml"
CPP_DIR="${PROJECT_DIR}/cpp"
JAVA_DIR="${PROJECT_DIR}/java"
STAGE_APK="${WORK_DIR}/stage.apk"
CLASSES_DIR="${WORK_DIR}/classes"
DEX_DIR="${WORK_DIR}/dex"
LIB_OUT="${WORK_DIR}/lib/arm64-v8a"

mkdir -p "${CLASSES_DIR}" "${DEX_DIR}" "${LIB_OUT}"

# 1. Compile native C++20 shared library with clang++ (-fno-exceptions -fno-rtti)
if [ -d "${CPP_DIR}" ]; then
    CPP_FILES="$(find "${CPP_DIR}" -maxdepth 3 -name '*.cpp')"
    if [ -n "${CPP_FILES}" ]; then
        CXX_BIN="$(command -v aarch64-linux-android26-clang++ || command -v clang++ || true)"
        if [ -z "${CXX_BIN}" ]; then
            echo "[apk-offline] ERROR: clang++ not installed inside sandbox." >&2
            exit 3
        fi
        echo "[apk-offline] Step 1/5: Compiling C++20 arm64-v8a native library..."
        # shellcheck disable=SC2086
        "${CXX_BIN}" -std=c++20 -fno-exceptions -fno-rtti -Wall -Wextra \
            -march=armv8.2-a+dotprod+fp16 -O3 -shared -fPIC -fuse-ld=lld \
            ${CPP_FILES} -llog -landroid -o "${LIB_OUT}/libapp_native.so"
    fi
fi

# 2. Package resources & manifest with aapt2
if command -v aapt2 >/dev/null 2>&1 && [ -f "${MANIFEST}" ]; then
    echo "[apk-offline] Step 2/5: Compiling resources with aapt2..."
    if [ -d "${RES_DIR}" ]; then
        aapt2 compile --dir "${RES_DIR}" -o "${WORK_DIR}/res.zip"
        aapt2 link -o "${STAGE_APK}" \
            -I "${ANDROID_JAR}" \
            --manifest "${MANIFEST}" \
            --java "${WORK_DIR}/gen" \
            "${WORK_DIR}/res.zip"
    else
        aapt2 link -o "${STAGE_APK}" \
            -I "${ANDROID_JAR}" \
            --manifest "${MANIFEST}"
    fi
fi

# 3. Compile Java/Kotlin bytecode & convert to classes.dex via d8
if [ -d "${JAVA_DIR}" ] && command -v javac >/dev/null 2>&1; then
    JAVA_FILES="$(find "${JAVA_DIR}" -maxdepth 6 -name '*.java')"
    if [ -n "${JAVA_FILES}" ]; then
        echo "[apk-offline] Step 3/5: Compiling Java sources & running d8..."
        # shellcheck disable=SC2086
        javac -cp "${ANDROID_JAR}" -d "${CLASSES_DIR}" ${JAVA_FILES}
        if command -v d8 >/dev/null 2>&1; then
            d8 --lib "${ANDROID_JAR}" --output "${DEX_DIR}" "$(find "${CLASSES_DIR}" -name '*.class')"
        fi
    fi
fi

# 4. Assemble APK container with zip (classes.dex + lib/arm64-v8a/*.so)
if [ -f "${STAGE_APK}" ]; then
    echo "[apk-offline] Step 4/5: Merging DEX and arm64-v8a native libs into APK..."
    if [ -f "${DEX_DIR}/classes.dex" ]; then
        (cd "${DEX_DIR}" && zip -uj "${STAGE_APK}" classes.dex)
    fi
    if ls "${LIB_OUT}"/*.so >/dev/null 2>&1; then
        (cd "${WORK_DIR}" && zip -ur "${STAGE_APK}" lib)
    fi
else
    echo "[apk-offline] ERROR: Stage APK was not produced (check AndroidManifest.xml and android.jar)." >&2
    exit 4
fi

# 5. Align & sign
echo "[apk-offline] Step 5/5: Aligning and signing APK..."
sign_and_align_apk "${STAGE_APK}"
echo "[apk-offline] SUCCESS: ${OUT_APK}"
