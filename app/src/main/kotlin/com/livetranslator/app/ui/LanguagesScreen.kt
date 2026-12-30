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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.OfflineCatalog
import com.livetranslator.app.ui.theme.LiveTranslatorTheme

@Composable
fun LanguagesScreen(onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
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
            Text("LANGUAGES", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Text(
            "Every language below is built into this app. Nothing is downloaded when you talk. Full means the voice is native English. Accented voice means the app can speak it with an English Kokoro voice.",
            color = Color(0xFFD5DCF0),
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search languages") },
        )
        Spacer(Modifier.height(12.dp))
        LanguageSection("Current languages", OfflineCatalog.languages.filter { it.current }, query)
        LanguageSection("More languages", OfflineCatalog.languages.filter { !it.current }, query)
    }
}

@Composable
private fun LanguageSection(title: String, items: List<com.livetranslator.app.domain.BuiltInLanguage>, query: String) {
    val shown = items.filter { Languages.matches(it.language, query) }
    if (shown.isEmpty()) return
    Text(title, color = Color(0xFF9AA6C2), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
    shown.forEach { item ->
        Text(
            "${languageFlag(item.language.code)}  ${item.language.nativeName}",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
        )
        Text(
            item.note,
            color = Color(0xFF9AA6C2),
            fontSize = 13.sp,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B16, widthDp = 412, heightDp = 915)
@Composable
private fun LanguagesPreview() {
    LiveTranslatorTheme {
        LanguagesScreen(onBack = {})
    }
}
