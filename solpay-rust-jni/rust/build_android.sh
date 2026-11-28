#!/usr/bin/env bash
set -euo pipefail

# Builds libsolpay_rust_core.so for all major Android ABIs and places them into
# solpay-rust-jni/src/main/jniLibs/ so Gradle packages them into the APK automatically.
#
# Prerequisites (local machine with Android NDK + Rust installed):
#   rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
#   cargo install cargo-ndk

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OUT_DIR="${SCRIPT_DIR}/../src/main/jniLibs"

mkdir -p "${OUT_DIR}"

echo "Running Rust unit tests..."
cargo test --manifest-path "${SCRIPT_DIR}/Cargo.toml"

echo "Cross-compiling libsolpay_rust_core.so for Android (arm64-v8a, armeabi-v7a, x86_64)..."
cargo ndk \
  -t arm64-v8a \
  -t armeabi-v7a \
  -t x86_64 \
  -o "${OUT_DIR}" \
  build --release --manifest-path "${SCRIPT_DIR}/Cargo.toml"

echo "Done! Native Rust JNI libraries generated in ${OUT_DIR}"
