#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -z "${ESPEAK_DIR:-}" ]]; then
    mkdir -p build
    tar xJf espeak-source.tar.xz -C build
    ESPEAK_DIR="$PWD/build/espeak-ng-1.52.0"
fi
s="$ESPEAK_DIR/src"
files=( "${BRIDGE:-phone.c}" "$s"/ucd-tools/src/{case,categories,ctype,proplist,scripts,tostring}.c "$s"/libespeak-ng/{common,mnemonics,error,ieee80,compiledata,compiledict,dictionary,encoding,intonation,langopts,numbers,phoneme,phonemelist,readclause,setlengths,soundicon,spect,ssml,synthdata,synthesize,tr_languages,translate,translateword,voices,wavegen,speech,espeak_api}.c )
flags=( -std=gnu11 -fwrapv -Os -fPIC -ffunction-sections -fdata-sections -fvisibility=hidden -DLIBESPEAK_NG_EXPORT=1 -I. -I"$s/include" -I"$s/ucd-tools/src/include" -shared -Wl,--version-script=exports.map -Wl,--no-undefined -Wl,--gc-sections -Wl,-soname,libluma.so )
if [[ "${1:-android}" == host ]]; then
    mkdir -p "${DEST:-build/host}"
    gcc -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" "${flags[@]}" "${files[@]}" -pthread -lm -o "${DEST:-build/host}/libluma.so"
    exit
fi
ndk="${ANDROID_NDK_HOME:-$ANDROID_NDK_ROOT}/toolchains/llvm/prebuilt/linux-x86_64/bin"
dest="${DEST:-../android/app/src/main/jniLibs/arm64-v8a}"
mkdir -p "$dest"
"$ndk/aarch64-linux-android26-clang" -Wl,-z,max-page-size=16384 "${flags[@]}" "${files[@]}" -lm -o "$dest/libluma.so"
"$ndk/llvm-strip" --strip-unneeded "$dest/libluma.so"
