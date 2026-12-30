# Live Translator

A simple Android app that listens, translates, and speaks the translation out loud. Built for a Galaxy S23 Ultra with optional Galaxy Buds.

## What it does

- Tap **Start** once. It keeps listening, translating, and speaking until you tap **Stop**.
- Defaults to English and Spanish. Tap a language to change it, or tap the swap button.
- Works with the phone alone, with Buds alone, or with both together.
- When Buds are connected, **Both** is the default: you speak into the Buds, the other person hears the translation on the phone speaker, then they speak toward the phone and you hear the translation in your Buds.
- A small mode chip can switch between Auto, Both, Buds, and Phone.
- Language choices and mode are remembered the next time you open the app.
- After the first language-pack download, translation can run offline.

## Install on the phone

1. Copy `dist/LiveTranslator.apk` to the Galaxy S23 Ultra.
2. Open the file. If Android asks, allow installs from that app (Files or Chrome).
3. Tap **Install**.
4. Open **Live Translator**.
5. The first time you tap **Start**, allow microphone, nearby devices / Bluetooth, and notifications.
6. Connect to Wi-Fi the first time so the English and Spanish language packs can download.

The APK is signed for sideloading. It is not a Play Store build.

## First conversation

1. Optional: connect Galaxy Buds.
2. Tap **Start**.
3. Speak a short sentence, then pause.
4. Read the live text and listen for the spoken translation.
5. Tap **Stop** when you are done.

If listening stops after the screen turns off, open Android Settings → Apps → Live Translator → Battery and choose **Unrestricted**.

## Build from source

You need JDK 17 and an Android SDK with platform 36.

```bash
./gradlew test assembleRelease
```

The signed APK is written to `app/build/outputs/apk/release/app-release.apk`.
