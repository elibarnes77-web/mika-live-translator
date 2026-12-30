package com.livetranslator.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.livetranslator.app.domain.CheckState
import com.livetranslator.app.domain.LanguageOfflineStatus
import com.livetranslator.app.domain.OfflineBackend
import com.livetranslator.app.domain.OfflineCatalog
import com.livetranslator.app.domain.OfflineLanguage
import com.livetranslator.app.ui.theme.LiveTranslatorTheme

private val Cyan = Color(0xFF3DDCFF)
private val Magenta = Color(0xFFE14BFF)

@Composable
fun OfflineLanguagesScreen(
    statuses: List<LanguageOfflineStatus>,
    busy: Boolean,
    message: String,
    onBack: () -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadLingala: () -> Unit,
    onHear: (LanguageOfflineStatus) -> Unit,
    onSpeak: (LanguageOfflineStatus) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF10182C), Color(0xFF0A1020), Color(0xFF070B16))))
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.navigationBars).union(WindowInsets.ime))
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("Back", color = Cyan) }
            Text("OFFLINE LANGUAGES", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Text(
            "Download on Wi-Fi. After that, these languages can translate, listen, and speak with mobile data off. If Hear or Speak stays open, tap it. Hear opens speech settings. Speak opens voice settings. Install the offline language there.",
            color = Color(0xFFD5DCF0),
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (busy) "Downloading…" else "Download all",
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(if (busy) Color(0xFF243049) else Magenta)
                .clickable(enabled = !busy, onClick = onDownloadAll)
                .padding(vertical = 14.dp),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (message.isNotBlank()) {
            Text(message, color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            statuses.forEach { status ->
                LanguageCard(
                    status = status,
                    busy = busy,
                    onDownloadLingala = onDownloadLingala,
                    onHear = { onHear(status) },
                    onSpeak = { onSpeak(status) },
                )
            }
        }
    }
}

@Composable
private fun LanguageCard(
    status: LanguageOfflineStatus,
    busy: Boolean,
    onDownloadLingala: () -> Unit,
    onHear: () -> Unit,
    onSpeak: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF151C2E))
            .padding(14.dp),
    ) {
        Text(
            "${languageFlag(status.language.language.code)}  ${status.language.language.englishName}",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CheckChip("Translate", status.translate, onClick = null)
            CheckChip(
                "Hear",
                status.hear,
                onClick = if (status.language.backend == OfflineBackend.ML_KIT && status.hear != CheckState.READY) onHear else null,
            )
            CheckChip(
                "Speak",
                status.speak,
                onClick = if (status.language.backend == OfflineBackend.ML_KIT && status.speak != CheckState.READY) onSpeak else null,
            )
        }
        Text(status.detail, color = Color(0xFF9AA6C2), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        if (status.language.backend == OfflineBackend.LINGALA_PACK && !status.fullyOffline) {
            TextButton(onClick = onDownloadLingala, enabled = !busy) {
                Text("Download Lingala pack", color = Cyan)
            }
        }
    }
}

@Composable
private fun CheckChip(label: String, state: CheckState, onClick: (() -> Unit)?) {
    val mark = when (state) {
        CheckState.READY -> "✓"
        CheckState.MISSING -> "…"
        CheckState.NEEDS_SYSTEM -> "↓"
        CheckState.UNAVAILABLE -> "–"
        CheckState.CHECKING -> "…"
    }
    val color = when (state) {
        CheckState.READY -> Color(0xFF2FBF71)
        CheckState.UNAVAILABLE -> Color(0xFF6E7894)
        else -> Color(0xFFFFD166)
    }
    Text(
        "$mark $label",
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1A2238))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        color = color,
        fontSize = 13.sp,
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF070B16, widthDp = 412, heightDp = 915)
@Composable
private fun OfflineLanguagesPreview() {
    OfflinePreviewContent(OfflineCatalog.screenLanguages)
}

@Preview(showBackground = true, backgroundColor = 0xFF070B16, widthDp = 412, heightDp = 1800)
@Composable
private fun OfflineLanguagesRestPreview() {
    OfflinePreviewContent(
        OfflineCatalog.screenLanguages.filter { it.language.code in setOf("pt", "de", "hi", "ko", "it", "lua", "kg") },
    )
}

@Composable
private fun OfflinePreviewContent(languages: List<OfflineLanguage>) {
    LiveTranslatorTheme {
        OfflineLanguagesScreen(
            statuses = languages.map { language ->
                val ready = language.language.code in setOf("en", "es", "fr")
                val unavailable = language.backend == OfflineBackend.UNAVAILABLE
                LanguageOfflineStatus(
                    language = language,
                    translate = when {
                        unavailable -> CheckState.UNAVAILABLE
                        ready -> CheckState.READY
                        else -> CheckState.MISSING
                    },
                    hear = when {
                        unavailable -> CheckState.UNAVAILABLE
                        ready -> CheckState.READY
                        else -> CheckState.NEEDS_SYSTEM
                    },
                    speak = when {
                        unavailable -> CheckState.UNAVAILABLE
                        language.language.code == "es" -> CheckState.READY
                        else -> CheckState.NEEDS_SYSTEM
                    },
                    detail = language.note,
                )
            },
            busy = false,
            message = "Connect to Wi-Fi, then tap Download all.",
            onBack = {},
            onDownloadAll = {},
            onDownloadLingala = {},
            onHear = {},
            onSpeak = {},
        )
    }
}
