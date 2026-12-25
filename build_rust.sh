#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
RUST_DIR="$ROOT_DIR/rust-core"
ANDROID_MAIN="$ROOT_DIR/android-app/app/src/main"
JNI_LIBS="$ANDROID_MAIN/jniLibs"
KOTLIN_OUT="$ANDROID_MAIN/java"

# Load Rust and Android env if not already exported
if [ -f "$HOME/.cargo/env" ]; then
  # shellcheck disable=SC1090
  source "$HOME/.cargo/env"
fi
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [ -z "${ANDROID_NDK_HOME:-}" ] && [ -d "$ANDROID_HOME/ndk" ]; then
  ANDROID_NDK_HOME="$(ls -d "$ANDROID_HOME/ndk"/* | sort -V | tail -n 1)"
  export ANDROID_NDK_HOME
fi

echo "==> Building Rust native libraries for Android (arm64-v8a, x86_64)..."
rm -rf "$JNI_LIBS"
mkdir -p "$JNI_LIBS" "$KOTLIN_OUT"
cd "$RUST_DIR"
cargo ndk \
  -P 26 \
  -t arm64-v8a \
  -t x86_64 \
  -o "$JNI_LIBS" \
  build --release

echo "==> Generating UniFFI Kotlin bindings..."
# Build host cdylib for uniffi-bindgen metadata extraction
cargo build --release --lib
HOST_LIB=""
if [ -f "$RUST_DIR/target/release/libweight_scale_core.dylib" ]; then
  HOST_LIB="$RUST_DIR/target/release/libweight_scale_core.dylib"
elif [ -f "$RUST_DIR/target/release/libweight_scale_core.so" ]; then
  HOST_LIB="$RUST_DIR/target/release/libweight_scale_core.so"
else
  HOST_LIB="$JNI_LIBS/arm64-v8a/libweight_scale_core.so"
fi

cargo run --bin uniffi-bindgen -- generate \
  --library "$HOST_LIB" \
  --language kotlin \
  --out-dir "$KOTLIN_OUT"

echo "==> Done!"
ls -lh "$JNI_LIBS"/*/*.so
find "$KOTLIN_OUT/uniffi" -name "*.kt"
