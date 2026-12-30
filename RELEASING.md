# Releasing Live Translator

1. Fetch models and native libraries:
   - `scripts/fetch-models.sh`
   - `scripts/build-native.sh`
2. Keep `keystore/livetranslator.jks` out of git. Release builds use that key so an update can install over an earlier Live Translator.
3. Build the signed APK:
   - `./gradlew :app:assembleRelease`
4. Copy the APK to `dist/LiveTranslator-2.0.apk` and write `dist/LiveTranslator-2.0.apk.sha256` with the SHA-256 hash.
5. Tag the commit `vX.Y.Z`, matching `versionName`.
6. Create a GitHub release for that tag. Attach the APK and the `.sha256` file. GitHub release assets can be up to 2 GB. Do not commit the APK or any file over 100 MB.

The in-app updater reads `https://api.github.com/repos/elibarnes77-web/mika-live-translator/releases/latest`, downloads the `.apk` asset, and checks it against the `<apk name>.sha256` asset.
