#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
tar xJf espeak-source.tar.xz -C build
cmake -G Ninja -S build/espeak-ng-1.52.0 -B build/data -DCMAKE_POLICY_VERSION_MINIMUM=3.5 -DUSE_LIBPCAUDIO=OFF -DUSE_ASYNC=OFF -DUSE_MBROLA=OFF -DUSE_LIBSONIC=OFF -DUSE_SPEECHPLAYER=OFF -DUSE_KLATT=OFF -DBUILD_TESTING=OFF
cmake --build build/data -j 4 --target espeak-ng-data/{fr,es,en,ko,de,ar,hi,sw,ru,it,pt}_dict
dest=../android/app/src/main/assets/espeak-ng-data
for f in $(find "$dest" -type f);do cmp "$f" "build/data/espeak-ng-data/${f#*espeak-ng-data/}";done
echo "Verified eSpeak pronunciation data"
