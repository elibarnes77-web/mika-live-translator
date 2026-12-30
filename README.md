# Live Translator

A simple Android app that listens, translates, and speaks the translation out loud. Built for a Galaxy S23 Ultra with optional Galaxy Buds. Version 1.5 installs over version 1.0, 1.1, 1.2, 1.3, or 1.4.

Set **My language** once. The default is English. After that, Live Translator detects whatever language is spoken. Speech in another language is translated into yours. **Auto** stays the default for the other person: when you speak, it translates into their most recently detected language, including a third language that appears mid-conversation, and Spanish until someone speaks. The middle pill can optionally lock that outgoing language. Tap it, pick a language, and your speech comes out in that language. Incoming speech still auto-detects and translates into My language. Tap **Auto** or **Use Auto** to switch back. The choice is remembered.

Version 1.2 keeps the 1.1 speech routing fixes and adds live interruption handling. It keeps listening while a translation is spoken, cuts the current voice when someone talks, ignores its own spoken translation, shows partial translations in short chunks, drops stale speech, and catches up the other speaker after overlap. Use **Text** to type a phrase, **Camera** to read text from a photo, and the speaker mark on a green bubble to replay a translation. Tap **Test voice** if you do not hear speech. If a voice is missing, tap **Install voice**. If playback fails, the screen shows the reason.

## What it does

- Tap **Mic** once. It keeps listening, translating, and speaking until you tap **Stop**.
- Set My language once. The other language stays on Auto unless you pick one.
- Tap the middle pill to lock Their language, or tap Auto to go back to detection.
- Open **Menu** for Test voice and Offline languages.
- Works with the phone alone, with Buds alone, or with both together.
- When Buds are connected, **Both** is the default: you speak into the Buds, the other person hears the translation on the phone speaker, then they speak toward the phone and you hear the translation in your Buds.
- A small mode chip can switch between Auto, Both, Buds, and Phone.
- My language, Auto or the locked Their language, the last detected partner language, and mode are remembered the next time you open the app.
- **Mika** is built into the app and is the only voice. She speaks with the Jasmine style from Pocket Dungeons: speed 0.66, pauses, and the same lengthening. English uses the packaged pronunciation library. Other languages are pronounced with espeak-ng and spoken in Mika's voice. Kokoro v1.0 was trained on English, Spanish, French, Japanese, Mandarin, Hindi, Italian, and Portuguese. Russian, German, Arabic, Korean, Swahili, and Cantonese use best-effort pronunciation in the same voice. If Mika cannot synthesize a phrase, the phone voice speaks it.
- After the first language-pack download, translation can run offline.
- **Offline languages** downloads translation packs on Wi-Fi and shows Translate, Hear, and Speak for each language. Lingala uses an optional pack of about 1.7 GB. Tshiluba and Kikongo are listed as not yet available.

## What Mika can say

- English, Spanish, French, Japanese, Mandarin, Hindi, Italian, and Portuguese are the languages Kokoro was trained to speak. Japanese kanji are converted to hiragana first. Mandarin tones are kept as Kokoro tone marks.
- Russian, German, Arabic, Korean, Swahili, Cantonese, and the other listed languages are spoken in Mika's voice with best-effort pronunciation. They are understandable to different degrees, and they do not sound native.
- Lingala and Galician have no pronunciation voice in the packaged data. Those phrases use the Lingala pack when it is installed, otherwise the phone voice.

## How language detection works

The Galaxy S23 Ultra can identify spoken language on the phone itself. Live Translator asks the on-device speech recognizer to detect the language of each utterance and switch to that language, then confirms the transcript with on-device language identification. Translation packs download the first time a new language appears. This stays fast. A bundled Whisper-style model would add extra delay on every phrase. The APK is larger in 1.5 because Mika's voice model is stored inside it.

Until the other person has spoken, your speech is translated into Spanish.

## Install on the phone

1. Copy `LiveTranslator.apk` to the Galaxy S23 Ultra.
2. Open the file. If Android asks, allow installs from that app (Files or Chrome).
3. Tap **Install**. This replaces version 1.0, 1.1, 1.2, 1.3, or 1.4.
4. Open **Live Translator**.
5. The first time you tap **Mic**, allow microphone, nearby devices / Bluetooth, and notifications. Camera is asked only if you use **Camera**.
6. Connect to Wi-Fi, open **Offline languages**, and tap **Download all**. If Hear or Speak is still open, tap it and install the offline language or voice on the system screen. Lingala is a separate optional download.

The APK is signed for sideloading. It is not a Play Store build. The first open copies Mika's voice onto the phone, which takes a few seconds.

## First conversation

1. Optional: connect Galaxy Buds.
2. Optional: tap **My · English** if your language is not English.
3. Leave the middle pill on **Auto**, or tap it to lock Their language.
4. Tap **Mic**.
5. Speak a short sentence, then pause. The other person can answer in their language.
6. Read the live text and listen for the spoken translation.
7. Tap **Stop** when you are done.

If listening stops after the screen turns off, open Android Settings → Apps → Live Translator → Battery and choose **Unrestricted**.

## Build from source

You need JDK 17 and an Android SDK with platform 36.

```bash
./gradlew test assembleRelease
```

The signed APK is written to `app/build/outputs/apk/release/app-release.apk`.
