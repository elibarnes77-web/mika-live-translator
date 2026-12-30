package com.livetranslator.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.livetranslator.app.domain.VoiceChoice
import com.livetranslator.app.domain.Voices

@Composable
fun VoiceScreen(
    selectedId: String,
    voices: List<VoiceChoice>,
    message: String?,
    pendingName: String?,
    onPick: (String) -> Unit,
    onAdd: () -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onConfirmName: (String) -> Unit,
    onCancelName: () -> Unit,
    onBack: () -> Unit,
) {
    var renameId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var nameText by remember(pendingName) { mutableStateOf(pendingName.orEmpty()) }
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
            Text("VOICES", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Text(
            "Mika Jasmine stays the default. The choice is remembered. Starting to talk stops whichever voice is speaking.",
            color = Color(0xFFD5DCF0),
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onAdd) { Text("Add voice", color = Color(0xFF3DDCFF), fontSize = 16.sp) }
        if (!message.isNullOrBlank()) {
            Text(message, color = Color(0xFFFFD28A), fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        voices.forEach { voice ->
            val selected = voice.id == selectedId
            val imported = Voices.isImported(voice.id)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) Color(0xFF1E3A5F) else Color(0xFF1A2238))
                    .clickable { onPick(voice.id) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(voice.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text(voice.detail, color = Color(0xFF9AA6C2), fontSize = 13.sp)
                if (imported) {
                    Row {
                        TextButton(onClick = {
                            renameId = voice.id
                            renameText = voice.label
                        }) { Text("Rename", color = Color(0xFF3DDCFF)) }
                        TextButton(onClick = { onDelete(voice.id) }) { Text("Delete", color = Color(0xFFFF8A80)) }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    if (pendingName != null) {
        AlertDialog(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.navigationBars).union(WindowInsets.ime))
                .padding(8.dp),
            onDismissRequest = onCancelName,
            title = { Text("Name this voice") },
            text = {
                OutlinedTextField(value = nameText, onValueChange = { nameText = it }, singleLine = true)
            },
            confirmButton = { TextButton(onClick = { onConfirmName(nameText) }) { Text("Preview and save") } },
            dismissButton = { TextButton(onClick = onCancelName) { Text("Cancel") } },
        )
    }
    val editing = renameId
    if (editing != null) {
        AlertDialog(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.navigationBars).union(WindowInsets.ime))
                .padding(8.dp),
            onDismissRequest = { renameId = null },
            title = { Text("Rename voice") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(editing, renameText)
                    renameId = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameId = null }) { Text("Cancel") } },
        )
    }
}
