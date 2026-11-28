#!/usr/bin/env bash
set -euo pipefail

# Reproduce the repository's native-enabled ARM64 Debug APK build without GitHub Actions.
# This compiles native code only; it does not download or run chat/ASR/TTS model weights.

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

readonly UPSTREAM_COMMIT="a50e14117d99181ba7f28047b451ba03ba1a09a9"
readonly GGML_SUBMODULE_COMMIT="a05c9922613c6a2230dbb1d0de679519ecafb4f0"
readonly TEXTNORM_SUBMODULE_COMMIT="170c571e75034c9a9f3bece9885c36d8dae77df2"
readonly NDK_VERSION="27.2.12479018"
readonly CMAKE_VERSION="3.22.1"

fail() { printf 'ERROR: %s\n' "$*" >&2; exit 1; }

[[ "$(uname -s)" == "Linux" ]] || fail "This script currently supports Linux build hosts only."
command -v git >/dev/null 2>&1 || fail "git is required."
command -v cargo >/dev/null 2>&1 || fail "Rust/Cargo is required."
command -v gradle >/dev/null 2>&1 || fail "Gradle 8.9 is required (the repository has no Gradle wrapper)."
command -v java >/dev/null 2>&1 || fail "JDK 17 is required."
java -version 2>&1 | grep -q '17\.' || fail "Use JDK 17."
gradle --version | grep -Eq '^Gradle 8\.9$' || fail "Use Gradle 8.9 to match the checked-in build workflow."

: "${ANDROID_HOME:?`ANDROID_HOME` must point to the Android SDK}"
[[ -f "$ANDROID_HOME/platforms/android-35/android.jar" ]] || fail "Install Android SDK Platform 35 first."
NDK_ROOT="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/$NDK_VERSION}"
[[ -d "$NDK_ROOT" ]] || fail "Android NDK $NDK_VERSION not found at $NDK_ROOT."
[[ -x "$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang" ]] || fail "Android ARM64 API 26 NDK linker is missing."
[[ -x "$ANDROID_HOME/cmake/$CMAKE_VERSION/bin/cmake" ]] || fail "Install Android SDK CMake $CMAKE_VERSION first."

BUILD_TMP="$(mktemp -d "${TMPDIR:-/tmp}/personal-ai-native-build.XXXXXX")"
cleanup() { rm -rf "$BUILD_TMP"; }
trap cleanup EXIT

UPSTREAM="$BUILD_TMP/ZONOS3-Mini"
git clone https://github.com/Zyphra/ZONOS3-Mini.git "$UPSTREAM"
git -C "$UPSTREAM" checkout "$UPSTREAM_COMMIT"
git -C "$UPSTREAM" submodule update --init servers/ggml/ggml third_party/zyphra-textnorm

[[ "$(git -C "$UPSTREAM" rev-parse HEAD)" == "$UPSTREAM_COMMIT" ]] || fail "Unexpected ZONOS3 upstream revision."
[[ "$(git -C "$UPSTREAM" rev-parse HEAD:servers/ggml/ggml)" == "$GGML_SUBMODULE_COMMIT" ]] || fail "Unexpected GGML submodule revision."
[[ "$(git -C "$UPSTREAM" rev-parse HEAD:third_party/zyphra-textnorm)" == "$TEXTNORM_SUBMODULE_COMMIT" ]] || fail "Unexpected text-normalizer submodule revision."

# Replace the upstream host-Cargo dependency with the Android ARM64 static archive,
# matching the repository's native GitHub workflow.
sed -i '/add_dependencies(zyphra-textnorm zyphra-textnorm-build)/d' "$UPSTREAM/servers/ggml/CMakeLists.txt"

NDK_BIN="$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$NDK_BIN/aarch64-linux-android26-clang"

cargo rustc --release --locked --lib -p zyphra-textnorm --features capi --crate-type staticlib \
  --manifest-path "$UPSTREAM/third_party/zyphra-textnorm/Cargo.toml" \
  --target aarch64-linux-android --target-dir "$BUILD_TMP/textnorm-android"

TEXTNORM_LIB="$BUILD_TMP/textnorm-android/aarch64-linux-android/release/libzyphra_textnorm.a"
[[ -s "$TEXTNORM_LIB" ]] || fail "Android ARM64 text-normalizer archive was not produced."

gradle testDebugUnitTest assembleDebug \
  -Pzonos3Source="$UPSTREAM/servers/ggml" \
  -PtextnormAndroidLib="$TEXTNORM_LIB" \
  --no-daemon

APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
[[ -s "$APK" ]] || fail "Native-enabled Debug APK was not produced."

printf '\nNative-enabled Debug APK created:\n%s\n' "$APK"
printf '\nSHA-256:\n'
sha256sum "$APK"
printf '\nNo chat, Whisper, or TTS model weights were downloaded or executed by this script.\n'
