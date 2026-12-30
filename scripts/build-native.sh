#!/usr/bin/env bash
# Build the arm64 CTranslate2 and SentencePiece libraries used by the offline translator.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-$HOME/Android/Sdk/ndk/27.2.12479018}}"
SRC="${NATIVE_SRC:-$ROOT/.native-src}"
ABI=arm64-v8a
PRE="$ROOT/app/src/main/cpp/prebuilt"
JNI="$ROOT/app/src/main/jniLibs/$ABI"
mkdir -p "$SRC" "$PRE/$ABI" "$PRE/include" "$JNI"

if [[ ! -d "$SRC/CTranslate2" ]]; then
  git clone --depth 1 --branch v4.9.5 --recursive https://github.com/OpenNMT/CTranslate2.git "$SRC/CTranslate2"
fi
if [[ ! -d "$SRC/sentencepiece" ]]; then
  git clone --depth 1 --branch v0.2.0 https://github.com/google/sentencepiece.git "$SRC/sentencepiece"
fi

cmake -S "$SRC/CTranslate2" -B "$SRC/build-ct2-android" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=Release \
  -DBUILD_CLI=OFF -DBUILD_SHARED_LIBS=ON \
  -DWITH_MKL=OFF -DWITH_OPENBLAS=OFF -DWITH_RUY=ON -DWITH_CUDA=OFF \
  -DOPENMP_RUNTIME=COMP \
  -DCMAKE_CXX_FLAGS="-fopenmp"
cmake --build "$SRC/build-ct2-android" -j"$(nproc)"

cmake -S "$SRC/sentencepiece" -B "$SRC/build-spm-android" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_shared \
  -DCMAKE_BUILD_TYPE=Release -DSPM_ENABLE_SHARED=OFF -DSPM_BUILD_TEST=OFF \
  -DCMAKE_POSITION_INDEPENDENT_CODE=ON
# The Android toolchain builds an arm64 flatc. Generate headers with a host flatc of the same version.
cmake --build "$SRC/build-spm-android" -j"$(nproc)" || true
FLATC_SRC="$(find "$SRC/build-spm-android" -type d -name flatbuffers-src | head -1)"
cmake -S "$FLATC_SRC" -B "$SRC/build-flatc-host" -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_C_COMPILER=/usr/bin/gcc -DCMAKE_CXX_COMPILER=/usr/bin/g++ \
  -DFLATBUFFERS_BUILD_TESTS=OFF
cmake --build "$SRC/build-flatc-host" --target flatc -j"$(nproc)"
printf '#!/bin/sh\nexec %s/build-flatc-host/flatc "$@"\n' "$SRC" > "$SRC/build-spm-android/_deps/flatbuffers-build/flatc"
chmod +x "$SRC/build-spm-android/_deps/flatbuffers-build/flatc"
# protoc is also cross-built for the phone. Build the same protobuf version for this computer.
PROTO_SRC="$(find "$SRC/build-spm-android" -type d -name protobuf-src | head -1)"
if [[ -z "$PROTO_SRC" ]]; then
  PROTO_SRC="$SRC/build-spm-android/third_party/protobuf-src"
fi
cmake -S "$PROTO_SRC" -B "$SRC/build-protoc-host" -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_C_COMPILER=/usr/bin/gcc -DCMAKE_CXX_COMPILER=/usr/bin/g++ \
  -Dprotobuf_BUILD_TESTS=OFF -Dprotobuf_BUILD_SHARED_LIBS=OFF
cmake --build "$SRC/build-protoc-host" --target protoc -j"$(nproc)"
HOST_PROTOC="$SRC/build-protoc-host/protoc"
test -x "$HOST_PROTOC"
for bin in "$SRC/build-spm-android/_deps/protobuf-build"/protoc "$SRC/build-spm-android/_deps/protobuf-build"/protoc-*; do
  [[ -e "$bin" || -L "$bin" ]] || continue
  rm -f "$bin"
  printf '#!/bin/sh\nexec %s "$@"\n' "$HOST_PROTOC" > "$bin"
  chmod +x "$bin"
done
rm -f "$SRC/build-spm-android/lite/sentencepiece_lite_generated.h"
cmake --build "$SRC/build-spm-android" -j"$(nproc)"

SPM_LIB="$(find "$SRC/build-spm-android" -name libsentencepiece.a | head -1)"
test -f "$SPM_LIB"
# Fold SentencePiece's static dependencies into one archive for the app link.
DEPS=()
while IFS= read -r lib; do
  DEPS+=("$lib")
done < <(find "$SRC/build-spm-android" -name 'libprotobuf-lite.a' -o -name 'libabsl_*.a' -o -name 'libutf8_validity.a' | sort)
rm -rf "$SRC/spm-deps" && mkdir -p "$SRC/spm-deps"
n=0
for lib in "${DEPS[@]}"; do
  dir="$SRC/spm-deps/src-$n"
  mkdir -p "$dir"
  (cd "$dir" && ar -x "$lib")
  n=$((n+1))
done
n=0
objs=()
while IFS= read -r obj; do
  n=$((n+1))
  dest=$(printf '%s/spm-deps/u%05d.o' "$SRC" "$n")
  cp "$obj" "$dest"
  objs+=("$dest")
done < <(find "$SRC/spm-deps" -name '*.o')
ar -crs "$PRE/$ABI/libsentencepiece_deps.a" "${objs[@]}"
cp "$SPM_LIB" "$PRE/$ABI/libsentencepiece.a"
cp "$SRC/build-ct2-android/libctranslate2.so" "$PRE/$ABI/libctranslate2.so"
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$PRE/$ABI/libctranslate2.so"
cp "$PRE/$ABI/libctranslate2.so" "$JNI/libctranslate2.so"
cp "$NDK/toolchains/llvm/prebuilt/linux-x86_64/lib/clang/18/lib/linux/aarch64/libomp.so" "$JNI/libomp.so"
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$JNI/libomp.so" || true

rm -rf "$PRE/include/ctranslate2" "$PRE/include/half_float" "$PRE/include/nlohmann"
cp -a "$SRC/CTranslate2/include/ctranslate2" "$PRE/include/"
cp -a "$SRC/CTranslate2/include/half_float" "$PRE/include/"
cp -a "$SRC/CTranslate2/include/nlohmann" "$PRE/include/"
cp "$SRC/build-ct2-android/ctranslate2_export.h" "$PRE/include/ctranslate2/" 2>/dev/null || \
  cp "$SRC/build-ct2-android/ctranslate2/ctranslate2_export.h" "$PRE/include/ctranslate2/"
cp "$SRC/sentencepiece/src/sentencepiece_processor.h" "$PRE/include/"
echo "Native libraries are ready."
ls -lh "$PRE/$ABI" "$JNI"
