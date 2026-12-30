package com.livetranslator.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.Languages

@Composable
fun LanguageSearchList(
    selectedCode: String?,
    excludeCode: String? = null,
    onPick: (AppLanguage) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            singleLine = true,
            label = { Text("Search languages") },
        )
        LanguageGroup("Current languages", Languages.current, query, selectedCode, excludeCode, onPick)
        LanguageGroup("More languages", Languages.more, query, selectedCode, excludeCode, onPick)
    }
}

@Composable
private fun LanguageGroup(
    title: String,
    languages: List<AppLanguage>,
    query: String,
    selectedCode: String?,
    excludeCode: String?,
    onPick: (AppLanguage) -> Unit,
) {
    val shown = languages.filter { it.code != excludeCode && Languages.matches(it, query) }
    if (shown.isEmpty()) return
    Text(title, color = Color(0xFF9AA6C2), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    shown.forEach { language ->
        val selectedNow = language.code == selectedCode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selectedNow) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .clickable { onPick(language) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text("${languageFlag(language.code)}  ${language.nativeName}", color = Color.White)
            Text(
                "${language.englishName} · ${Languages.speechSupport(language.code).label}",
                color = Color(0xFF9AA6C2),
                fontSize = 12.sp,
            )
        }
    }
}
