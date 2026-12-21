#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
CRATE_DIR="$ROOT_DIR/rust/capsule_core"
JNI_LIBS_DIR="$ROOT_DIR/app/src/main/jniLibs"
NDK_BIN="${ANDROID_NDK_HOME:-/opt/android/sdk/ndk/28.2.13676358}/toolchains/llvm/prebuilt/linux-x86_64/bin"

if [ -f "$HOME/.cargo/env" ]; then
  # shellcheck disable=SC1091
  . "$HOME/.cargo/env"
fi

export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$NDK_BIN/aarch64-linux-android24-clang"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_AR="$NDK_BIN/llvm-ar"
export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$NDK_BIN/armv7a-linux-androideabi24-clang"
export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_AR="$NDK_BIN/llvm-ar"
export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$NDK_BIN/x86_64-linux-android24-clang"
export CARGO_TARGET_X86_64_LINUX_ANDROID_AR="$NDK_BIN/llvm-ar"
export CARGO_TARGET_I686_LINUX_ANDROID_LINKER="$NDK_BIN/i686-linux-android24-clang"
export CARGO_TARGET_I686_LINUX_ANDROID_AR="$NDK_BIN/llvm-ar"

build_abi() {
  local target="$1"
  local abi="$2"
  echo "Building capsule_core for $target ($abi)..."
  cargo build --manifest-path "$CRATE_DIR/Cargo.toml" --release --target "$target"
  mkdir -p "$JNI_LIBS_DIR/$abi"
  cp "$CRATE_DIR/target/$target/release/libcapsule_core.so" "$JNI_LIBS_DIR/$abi/libcapsule_core.so"
}

build_abi "aarch64-linux-android" "arm64-v8a"
build_abi "armv7-linux-androideabi" "armeabi-v7a"
build_abi "x86_64-linux-android" "x86_64"
build_abi "i686-linux-android" "x86"

echo "All Android JNI libraries built into $JNI_LIBS_DIR"
