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
        Text("Live Translator 2.1.2", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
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
    "Translation: M2M-100 418M, Meta, MIT, for every listed language except Lingala, Kikongo, and Tshiluba. Those three use Helsinki-NLP Opus-MT models, Apache-2.0, through English. Cantonese goes through Mandarin, then a Cantonese wording step, and stays marked experimental.",
    "Translation runtime: CTranslate2, MIT, and SentencePiece, Apache-2.0.",
    "Voice: Kokoro-82M v1.0 int8, hexgrad, Apache-2.0. Voices are Mika Jasmine, Mika Luma Soft, Kit, and Edric. Jasmine and Luma Soft use their original Pocket Dungeons style tables and settings.",
    "Kit and Edric are Pocket Dungeons 1.2.1 NPC speaker tables. Kokoro-82M v1.0 by hexgrad, Apache License 2.0. Source https://huggingface.co/hexgrad/Kokoro-82M and voice files https://huggingface.co/hexgrad/Kokoro-82M/tree/f3ff3571791e39611d31c381e3a41a3af07b4987/voices. The .bin files are modified weight tables. They combine numeric speaker data from the official English .pt files, remove the singleton dimension, and store the result as headerless little-endian binary32. These derived tables are Apache-2.0. Keep this notice and the full license with redistributed copies.",
    "Kit Quickstep, npc_m03.bin, is 88% am_puck.pt and 12% am_liam.pt. Edric Vale, npc_m04.bin, is 86% bm_lewis.pt and 14% bm_george.pt. Source files am_puck.pt, am_liam.pt, bm_lewis.pt, and bm_george.pt are hexgrad/Kokoro-82M, Apache-2.0.",
    "Pronunciation: eSpeak NG 1.52.0 and the Jasmine language adapters are GPL-3.0-or-later. Commercial use is allowed. The GPL requires the corresponding source and notices to stay available with the app.",
    "Microsoft ONNX Runtime 1.22.0, MIT, runs the Kokoro voice.",
    "Mandarin data: pypinyin, pinyin-data, phrase-pinyin-data, and pinyin-to-ipa are MIT. Misaki and OpenCC are Apache-2.0.",
    "Cantonese data: ToJyutping, BSD-2-Clause.",
    "Japanese data: Janome and Cutlet/Misaki rules are Apache-2.0 and MIT. The reading lexicon is derived from IPADIC, NAIST, with the IPADIC copyright notice and the ICOT free-software conditions.",
    "No component in this build is limited to non-commercial use. NLLB is not included.",
)
