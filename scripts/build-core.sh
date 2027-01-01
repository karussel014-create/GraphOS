#!/usr/bin/env bash
# Rebuilds the Rust core JNI library for Android arm64-v8a.
# Requires Rust with the aarch64-linux-android standard library installed
# (Termux's rust package includes it; on desktop use `rustup target add aarch64-linux-android`
# plus an Android NDK clang linker).
set -euo pipefail
cd "$(dirname "$0")/../core-rust"

cargo test
cargo build --release --target aarch64-linux-android

mkdir -p ../app/src/main/jniLibs/arm64-v8a
if command -v llvm-strip >/dev/null 2>&1; then
  llvm-strip -o ../app/src/main/jniLibs/arm64-v8a/libgraphos_core.so \
    target/aarch64-linux-android/release/libgraphos_core.so
else
  cp target/aarch64-linux-android/release/libgraphos_core.so \
    ../app/src/main/jniLibs/arm64-v8a/libgraphos_core.so
fi
echo "Updated app/src/main/jniLibs/arm64-v8a/libgraphos_core.so"
