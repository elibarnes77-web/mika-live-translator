# Live Translator

**Talk, and Mika answers in the other language. Everything stays on the phone.**

Live Translator listens to a conversation, translates each turn, and speaks the translation in the selected voice. Version 2.1 is fully offline after you install it. Hearing, translation, and speech all run on the phone, including in airplane mode.

[**Download latest APK**](https://github.com/elibarnes77-web/mika-live-translator/releases/latest)

The download is large because the speech and translation models are inside the APK. Keep a few gigabytes free. The first open copies those models onto the phone and shows a progress screen. After that, talking does not need a network.

## Screenshots

<p>
  <img src="docs/screenshots/idle.png" alt="Live Translator ready to listen" width="240" />
  <img src="docs/screenshots/conversation.png" alt="A translated conversation with Mika" width="240" />
  <img src="docs/screenshots/languages.png" alt="Built-in language list" width="240" />
</p>

## Install

1. Open [the latest release](https://github.com/elibarnes77-web/mika-live-translator/releases/latest) on the phone.
2. Download `LiveTranslator-2.1.1.apk`. The matching `.sha256` file is the checksum, if you want to verify the download.
3. Open the APK. If Android asks, allow installs from that browser or Files app.
4. Tap **Install**. Version 2.1 installs over Live Translator 1.0 through 2.0.
5. Allow the microphone. The first open prepares the offline models. Then tap **Mic** and talk.

This build is for 64-bit ARM phones, Android 8 or newer. It was built for a Galaxy S23 Ultra, with optional Galaxy Buds.

## How a conversation works

Set **My language** once. English is the default. After that, Live Translator detects the language being spoken.

- Speech in another language is translated into yours.
- **Auto** stays the default for the other person. When you speak, the app translates into their most recently detected language, and into Spanish until someone else has spoken.
- The middle pill can lock Their language. Tap **Auto** to go back to detection. The choice is remembered.
- Tap **Mic** once. It keeps listening until you tap **Stop**.
- If someone starts talking while Mika is speaking, she stops and the app listens.
- **Text** translates a typed phrase. The translated text always stays on screen.
- **Menu** has Test voice, Voices, Repeat in English, Languages, Check for updates, and About. Mika Jasmine is the default voice. Menu, Voices can switch to Mika Luma Soft, Kit, or Edric, or add another voice. Repeat in English is off until you turn it on. When it is on, each turn is spoken again in English after the translation, unless that translation was already English.

## How to add a voice

Open **Menu > Voices > Add voice**. Choose a Kokoro style `.bin` file, or a voice pack `.zip` that contains that `.bin` and an optional `manifest.json`. The file must be exactly 522,240 bytes. Give the voice a name, listen to the short English preview, and it is saved on this phone. Imported voices stay after an app update. Built-in voices cannot be deleted.

When Buds are connected, **Both** is the default: you speak into the Buds, the other person hears the translation on the phone speaker, then they speak toward the phone and you hear the translation in your Buds. A small mode chip can switch Auto, Both, Buds, and Phone.

## Languages

The current languages stay at the top of the list: English, Spanish, French, German, Italian, Portuguese, Mandarin Chinese, Cantonese, Japanese, Korean, Arabic, Hindi, Russian, Swahili, Lingala, Kikongo, and Tshiluba.

More languages are included when Whisper can hear them, M2M-100 can translate them, and eSpeak NG can pronounce them. The language list can be searched. English is marked Full. Other spoken languages are marked Accented voice, because the Kokoro voice is an English voice.

Mika speaks the listed languages. Cantonese, Lingala, Kikongo, and Tshiluba are experimental, so the translated text stays on screen. Cantonese translation goes through Mandarin and then a Cantonese wording step. Kikongo and Tshiluba can be chosen as output languages. Whisper does not name those two languages when it listens, so speaking them may be heard as another language.

Photo reading is not included. Type the text instead.

## Offline

After install, Live Translator does not download models and does not use Google speech or translation services. Airplane mode works from the first conversation, once the first-open copy has finished.

The only network use is the optional update check. On launch, at most once a day, and from **Menu > Check for updates**, the app asks GitHub whether a newer release exists. If the phone is offline, that check fails quietly and the translator keeps working. An update download is large, so Wi-Fi is recommended. The app checks the download against the published SHA-256 before it offers to install.

## Support

If Live Translator helps you, you can support Eli here:

Donation link coming soon.

## Credits

- Speech recognition: Whisper base, OpenAI, MIT, run with sherpa-onnx, Apache-2.0.
- Translation: M2M-100 418M, Meta, MIT, plus Helsinki-NLP Opus-MT models, Apache-2.0, for Lingala, Kikongo, and Tshiluba.
- Translation runtime: CTranslate2, MIT, and SentencePiece, Apache-2.0.
- Voice: Kokoro-82M, Apache-2.0, with Jasmine, Luma Soft, Kit, and Edric. Kit and Edric are Apache-2.0 Pocket Dungeons NPC blends of official Kokoro voices.
- Pronunciation: eSpeak NG and the Jasmine language adapters, GPL-3.0-or-later. Commercial use is allowed. The corresponding source is in `third_party/mika-jasmine`.
- Voice runtime: ONNX Runtime 1.22.0, MIT.

No bundled piece is limited to non-commercial use. The full license list is in [NOTICE](NOTICE) and in the app under **Menu > About**. The app itself is GPL-3.0-or-later; see [LICENSE](LICENSE).

## Build from source

You need JDK 17 or newer, the Android SDK, and NDK 27.

```bash
scripts/fetch-models.sh
scripts/build-native.sh
./gradlew :app:assembleRelease
```

Model files and the signed APK stay out of git. See [RELEASING.md](RELEASING.md).
