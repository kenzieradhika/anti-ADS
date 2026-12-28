#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$PWD/app/build/rust-libs"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
flags=(--edition=2021 --crate-type=cdylib -C opt-level=s -C panic=abort -C strip=symbols)
if [[ ${1:-} == host ]]; then
  cc -fPIC -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -c native/bridge.c -o "$tmp/bridge.o"
  rustc native/matcher.rs "${flags[@]}" -C link-arg="$tmp/bridge.o" -o "$tmp/libantiads.so"
  javac -d "$tmp" app/src/main/java/id/wok/antiiklan/DomainRules.java tests/id/wok/antiiklan/RustTest.java
  java -ea -Djava.library.path="$tmp" -cp "$tmp" id.wok.antiiklan.RustTest
  exit
fi
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
ndk="${ANDROID_NDK_HOME:-}"
if [[ ! -d "$ndk/toolchains/llvm" ]]; then ndk=$(find "$sdk/ndk" -mindepth 1 -maxdepth 1 -type d|sort -V|tail -1); fi
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
test -x "$bin/clang"
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
compile() {
  local abi=$1 target=$2 clang="$bin/${3}28-clang"
  mkdir -p "$out/$abi"
  "$clang" -O2 -fPIC -c native/bridge.c -o "$tmp/bridge.o"
  rustc native/matcher.rs "${flags[@]}" --target "$target" -C linker="$clang" -C link-arg="$tmp/bridge.o" -C link-arg=-Wl,-z,max-page-size=16384 -o "$out/$abi/libantiads.so"
  "$bin/llvm-nm" -D "$out/$abi/libantiads.so" | grep ' T Java_id_wok_antiiklan_RustIndex_lookup'
  echo "Rust JNI built: $abi"
}
compile arm64-v8a aarch64-linux-android aarch64-linux-android
compile armeabi-v7a armv7-linux-androideabi armv7a-linux-androideabi
compile x86_64 x86_64-linux-android x86_64-linux-android
compile x86 i686-linux-android i686-linux-android
