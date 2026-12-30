package com.livetranslator.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF10182C), Color(0xFF0A1020), Color(0xFF070B16))))
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.navigationBars).union(WindowInsets.ime))
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 8.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("Back", color = Color(0xFF3DDCFF)) }
            Text("ABOUT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Text("Live Translator 2.0.0", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        ABOUT_LINES.forEach { line ->
            Text(line, color = Color(0xFFD5DCF0), fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}

private val ABOUT_LINES = listOf(
    "Hearing, translation, and Mika's voice all run on this phone. The app works in airplane mode.",
    "The only network use is the optional update check. Internet permission exists only so Menu, Check for updates, and a once-a-day launch check can ask GitHub for a newer release. If the phone is offline, that check fails quietly and the translator keeps working.",
    "Speech recognition: Whisper base, OpenAI, MIT, run with sherpa-onnx, Apache-2.0. sherpa-onnx statically links its own ONNX Runtime build for recognition.",
    "Translation: M2M-100 418M, Meta, MIT, for English, Spanish, French, Japanese, Mandarin, Russian, Portuguese, Italian, German, Hindi, Korean, Arabic, and Swahili. Lingala, Kikongo, and Tshiluba use Helsinki-NLP Opus-MT models, Apache-2.0, through English. Cantonese goes through Mandarin, then a Cantonese wording step, and stays marked experimental.",
    "Translation runtime: CTranslate2, MIT, and SentencePiece, Apache-2.0.",
    "Voice: Kokoro-82M v1.0 int8, hexgrad, Apache-2.0, with the Jasmine voice file. Mika is the only voice.",
    "Pronunciation: eSpeak NG 1.52.0 and the Jasmine language adapters are GPL-3.0-or-later. Commercial use is allowed. The GPL requires the corresponding source and notices to stay available with the app.",
    "Microsoft ONNX Runtime 1.22.0, MIT, runs the Kokoro voice.",
    "Mandarin data: pypinyin, pinyin-data, phrase-pinyin-data, and pinyin-to-ipa are MIT. Misaki and OpenCC are Apache-2.0.",
    "Cantonese data: ToJyutping, BSD-2-Clause.",
    "Japanese data: Janome and Cutlet/Misaki rules are Apache-2.0 and MIT. The reading lexicon is derived from IPADIC, NAIST, with the IPADIC copyright notice and the ICOT free-software conditions.",
    "No component in this build is limited to non-commercial use. NLLB is not included.",
)
