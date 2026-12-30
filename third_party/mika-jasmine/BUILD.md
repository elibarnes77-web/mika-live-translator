# Rebuild and verification

The Android runtime is the drop-in tree under android/app/src/main. It needs no Python, SDK tools, external language service, network permission or locally installed eSpeak. Keep the original model and ONNX Runtime already used by the app.

## Development on Linux x86-64

- Rebuild the ARM64 library from the root of this kit with `ANDROID_NDK_HOME=/path/to/android-ndk-r27c bash native/build.sh`. The Android 26 compiler targets arm64-v8a with 16 KiB load alignment. Only four JNI functions are exported. Native builds use the bundled source archive and no Git checkout.
- Rebuild and compare the eSpeak files with `bash native/rebuild-data.sh`. This requires a host C/C++ compiler, CMake, Ninja, tar and xz. Building the optional Mandarin, Cantonese and Japanese data from scratch is documented in the two scripts under dictionaries and the source notes in docs/dictionaries. The phone uses the included binary tables directly.
- Set JAVA_HOME to a JDK 17 or later, ORT_JAR to the desktop onnxruntime-1.22.0.jar and MODEL to your existing kokoro-v1.0.int8.onnx. Run `bash tests/check.sh`. Set RENDER_DIR to an unused absolute path to also render the entire sample set. The tool uses a temporary directory for the Android asset installation test. Android stubs and the desktop JAR belong in tests only.
- Verify shipped WAVs independently with `python3 tests/check_wavs.py`. Verify the unmodified kit before rebuilding with `sha256sum -c SHA256SUMS` from this directory.

## What passed

- The exact packaged ARM64 binary loaded under an Android 8.0 API 26 Bionic linker with QEMU. A small mock JNI harness compared 18 original English IPA strings byte for byte, repeatedly reset the current language to English and ran 208 concurrent conversions across 13 raw voice IDs. It checked the Java callback signature with a stub. See tests/arm64-results.txt and tests/Arm64Probe.c.
- The real Java callbacks ran on a host JVM with a Linux build of the same C adapter. The phoneme suite covered 49 inputs including language aliases, plus deliberate rejection of unsupported codes. See tests/phrases-checked.tsv. The standalone Japanese suite exercised 23 cases, and the Chinese suite checked 15 inputs covering Mandarin and Cantonese.
- The 17 WAVs are genuine local inference using these Java adapters, ONNX Runtime CPU 1.22.0 on Linux, the user's v1.0 INT8 export and the original Jasmine style. All had distinct, non-silent, unclipped PCM, each with a final 800 ms gap. The English reference and original engine produced identical PCM including the final pause. Both SHA-256 values were 768c1938240af6cb9eaa852b9276622050df39564013b3b8c1c9c268e765ff6a on this host. Other hardware may vary.
- A host Android fixture verified first-run extraction, repair of a deliberately altered cached test asset, loading the existing model by path, cancellation before playback and two separate 38,400-byte silent segments for two sentences. All 34 packaged assets passed the Android Build Tools 35 AAPT2 byte round trip. The six Java sources compiled against Android 35 and the ONNX Runtime Android 1.22.0 classes and converted to DEX with D8 for min API 26.
- The included eSpeak source reproduced the pronunciation data, and the host test script ran from an isolated copy of this kit.

## Still to test in Live Translator

No handset, live app, microphone, live translation, Bluetooth or AudioTrack listening test was performed. Test a shrunk release on the target phone in airplane mode. Switch from English to each language and back, try cancellation, and review several unseen phrases with native listeners. Include names, numbers and questions. Accuracy on a single example is insufficient to certify a dialect or tone pattern.
