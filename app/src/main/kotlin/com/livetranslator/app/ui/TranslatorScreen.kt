package com.livetranslator.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.livetranslator.app.update.UpdateDialogKind
import com.livetranslator.app.update.UpdateDialogSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.ConversationTurn
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.session.ConversationLine
import com.livetranslator.app.session.SessionPhase
import com.livetranslator.app.session.TranslatorUiState
import com.livetranslator.app.tts.MikaLanguages
import com.livetranslator.app.ui.theme.LiveTranslatorTheme
import kotlin.math.PI
import kotlin.math.sin

private val BlueBubble = Color(0xFF2F6BFF)
private val GreenBubble = Color(0xFF2FBF71)
private val Cyan = Color(0xFF3DDCFF)
private val Magenta = Color(0xFFE14BFF)

@Composable
fun TranslatorScreen(
    state: TranslatorUiState,
    onStartStop: () -> Unit,
    onPickMine: (AppLanguage) -> Unit,
    onPickTheir: (AppLanguage?) -> Unit,
    onCycleMode: () -> Unit,
    onTestVoice: () -> Unit,
    onFixVoice: () -> Unit,
    onTranslateText: (String) -> Unit,
    onCamera: () -> Unit,
    onReplay: (ConversationLine) -> Unit,
    onOffline: () -> Unit,
    onVoice: () -> Unit = {},
    onToggleRepeatEnglish: () -> Unit = {},
    onAbout: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    updateKind: UpdateDialogKind? = null,
    updateTitle: String? = null,
    updateNotes: String? = null,
    updateProgress: String? = null,
    updateProgressFraction: Float? = null,
    updateFailed: Boolean = false,
    updateDownloading: Boolean = false,
    updateBrowserUrl: String? = null,
    onDownloadUpdate: () -> Unit = {},
    onDownloadInBrowser: () -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onCancelUpdate: () -> Unit = {},
    onHideUpdate: () -> Unit = {},
    onRetryUpdate: () -> Unit = {},
) {
    var pickingMine by remember { mutableStateOf(false) }
    var pickingTheir by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    var seenRunning by remember { mutableStateOf(state.running) }
    var seenInterrupted by remember { mutableStateOf(state.interrupted) }

    LaunchedEffect(state.running) {
        if (state.running != seenRunning) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            seenRunning = state.running
        }
    }
    LaunchedEffect(state.interrupted) {
        if (state.interrupted && !seenInterrupted) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        seenInterrupted = state.interrupted
    }
    LaunchedEffect(state.lines.size) {
        if (state.lines.isNotEmpty()) listState.animateScrollToItem(state.lines.lastIndex)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF10182C), Color(0xFF0A1020), Color(0xFF070B16)),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.navigationBars).union(WindowInsets.ime))
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 8.dp),
        ) {
            Header(
                menuOpen = menuOpen,
                onMenu = { menuOpen = true },
                onDismissMenu = { menuOpen = false },
                voiceNote = state.voiceNote,
                onTestVoice = {
                    menuOpen = false
                    onTestVoice()
                },
                onOffline = {
                    menuOpen = false
                    onOffline()
                },
                onVoice = {
                    menuOpen = false
                    onVoice()
                },
                repeatEnglish = state.repeatEnglish,
                onToggleRepeatEnglish = {
                    onToggleRepeatEnglish()
                },
                onAbout = {
                    menuOpen = false
                    onAbout()
                },
                onCheckUpdates = {
                    menuOpen = false
                    onCheckUpdates()
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = liveStatus(state),
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFD5DCF0),
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            LanguageRow(
                state = state,
                onMine = { if (!state.running) pickingMine = true },
                onTheir = { pickingTheir = true },
                onCycleMode = onCycleMode,
            )
            Text(
                text = state.voiceNote,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = Color(0xFF9AA6C2),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            ConversationList(
                lines = state.lines,
                listState = listState,
                onReplay = onReplay,
                modifier = Modifier.weight(1f),
            )
            if (state.voiceMessage == MikaLanguages.UNAVAILABLE) {
                Text(
                    text = MikaLanguages.UNAVAILABLE,
                    color = Color(0xFF9AA6C2),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    textAlign = TextAlign.Center,
                )
            } else if (state.error != null || state.needsVoiceInstall) {
                Text(
                    text = state.error ?: state.voiceMessage ?: "A speech voice is missing.",
                    color = Color(0xFFFFB4AB),
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                if (state.needsVoiceInstall) {
                    TextButton(onClick = onFixVoice) { Text("Install voice") }
                }
            }
            ControlRow(
                running = state.running,
                onCamera = onCamera,
                onMic = onStartStop,
                onText = { typing = true },
            )
            VoiceWaveform(
                level = if (state.running) state.voiceLevel else 0.18f,
                active = state.running,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(top = 8.dp),
            )
        }
    }

    if (pickingMine) {
        LanguagePickerDialog(
            title = "My language",
            selected = state.pair.mine,
            onDismiss = { pickingMine = false },
            onPick = {
                onPickMine(it)
                pickingMine = false
            },
        )
    }
    if (pickingTheir) {
        TheirLanguageDialog(
            selected = state.theirOverride,
            mine = state.pair.mine,
            onDismiss = { pickingTheir = false },
            onPick = {
                onPickTheir(it)
                pickingTheir = false
            },
        )
    }
    if (updateKind != null) {
        UpdateDialog(
            kind = updateKind,
            title = updateTitle ?: UpdateDialogSpec.of(updateKind).title,
            notes = updateNotes,
            progress = updateProgress,
            progressFraction = updateProgressFraction,
            failed = updateFailed,
            downloading = updateDownloading,
            browserUrl = updateBrowserUrl,
            onDownload = onDownloadUpdate,
            onDownloadInBrowser = onDownloadInBrowser,
            onDismiss = onDismissUpdate,
            onCancel = onCancelUpdate,
            onHide = onHideUpdate,
            onRetry = onRetryUpdate,
        )
    }
    if (typing) {
        AlertDialog(
            modifier = dialogInsets(),
            onDismissRequest = { typing = false },
            title = { Text("Type to translate") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Enter a phrase") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTranslateText(draft)
                        draft = ""
                        typing = false
                    },
                ) { Text("Translate") }
            },
            dismissButton = { TextButton(onClick = { typing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Header(
    menuOpen: Boolean,
    onMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    voiceNote: String,
    onTestVoice: () -> Unit,
    onOffline: () -> Unit,
    onVoice: () -> Unit,
    repeatEnglish: Boolean,
    onToggleRepeatEnglish: () -> Unit,
    onAbout: () -> Unit,
    onCheckUpdates: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Canvas(Modifier.size(34.dp)) {
                drawCircle(Cyan, radius = size.minDimension * 0.28f, center = Offset(size.width * 0.38f, size.height * 0.42f))
                drawCircle(Magenta, radius = size.minDimension * 0.28f, center = Offset(size.width * 0.62f, size.height * 0.42f))
                drawCircle(Color(0xFFFFD166), radius = size.minDimension * 0.22f, center = Offset(size.width * 0.50f, size.height * 0.64f))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = "LIVE TRANSLATOR",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                letterSpacing = 0.6.sp,
            )
        }
        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            Text(
                text = "Menu",
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1A2238))
                    .clickable(onClick = onMenu)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { contentDescription = "Menu" },
                color = Cyan,
                fontSize = 13.sp,
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = onDismissMenu) {
                DropdownMenuItem(text = { Text("Test voice") }, onClick = onTestVoice)
                DropdownMenuItem(text = { Text("Voices") }, onClick = onVoice)
                DropdownMenuItem(
                    text = { Text(if (repeatEnglish) "Repeat in English: On" else "Repeat in English: Off") },
                    onClick = onToggleRepeatEnglish,
                )
                DropdownMenuItem(text = { Text("Languages") }, onClick = onOffline)
                DropdownMenuItem(text = { Text("Check for updates") }, onClick = onCheckUpdates)
                DropdownMenuItem(text = { Text("About") }, onClick = onAbout)
                DropdownMenuItem(
                    text = { Text(voiceNote, fontSize = 12.sp) },
                    onClick = onDismissMenu,
                )
            }
        }
    }
}

@Composable
private fun LanguageRow(
    state: TranslatorUiState,
    onMine: () -> Unit,
    onTheir: () -> Unit,
    onCycleMode: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LanguageChip(
            text = "My · ${languageFlag(state.pair.mine.code)} ${state.pair.mine.englishName}",
            onClick = onMine,
            modifier = Modifier.weight(1f),
        )
        LanguageChip(
            text = theirPillText(state),
            onClick = onTheir,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (state.modeOverride == AudioMode.AUTO) state.effectiveMode.chipLabel else state.modeOverride.chipLabel,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A2238))
                .clickable(enabled = state.budsConnected, onClick = onCycleMode)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            color = Color(0xFFC5CEE0),
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun LanguageChip(text: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF151C2E))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        color = Color.White,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ConversationList(
    lines: List<ConversationLine>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onReplay: (ConversationLine) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("Your conversation will appear here", color = Color(0xFF9AA6C2), textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
    ) {
        items(lines, key = { it.id }) { line ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Bubble(text = line.original, color = BlueBubble, alignEnd = false, onReplay = null)
                Bubble(
                    text = line.translation.ifBlank { "…" },
                    color = GreenBubble,
                    alignEnd = true,
                    onReplay = { onReplay(line) },
                )
                if (line.englishRepeat.isNotBlank()) {
                    Bubble(
                        text = line.englishRepeat,
                        color = Color(0xFF3D4C78),
                        alignEnd = true,
                        onReplay = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun Bubble(text: String, color: Color, alignEnd: Boolean, onReplay: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(color)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = text, color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f, fill = false))
            if (onReplay != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "▶",
                    color = Color.White,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onReplay)
                        .padding(4.dp)
                        .semantics { contentDescription = "Replay translation" },
                )
            }
        }
    }
}

@Composable
private fun ControlRow(
    running: Boolean,
    onCamera: () -> Unit,
    onMic: () -> Unit,
    onText: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        SideButton(label = "Camera", glyph = "▣", onClick = onCamera)
        MicOrb(running = running, onClick = onMic)
        SideButton(label = "Text", glyph = "☰", onClick = onText)
    }
}

@Composable
private fun SideButton(label: String, glyph: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color(0xFF1A2238))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(glyph, color = Color.White, fontSize = 20.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color(0xFFC5CEE0), fontSize = 12.sp)
    }
}

@Composable
private fun MicOrb(running: Boolean, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "mic")
    val glow by pulse.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
        label = "glow",
    )
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(118.dp)) {
            drawCircle(
                brush = Brush.radialGradient(listOf(Cyan.copy(alpha = 0.28f * glow), Color.Transparent)),
                radius = size.minDimension / 2f,
            )
        }
        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Cyan, Color(0xFF6A5CFF), Magenta)))
                .clickable(onClick = onClick)
                .semantics {
                    role = Role.Button
                    contentDescription = if (running) "Stop translating" else "Start translating"
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (running) "Stop" else "Mic", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }
    }
}

@Composable
private fun VoiceWaveform(level: Float, active: Boolean, modifier: Modifier = Modifier) {
    val motion = rememberInfiniteTransition(label = "wave")
    val phase by motion.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (active) 1400 else 2600, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    Canvas(modifier) {
        val colors = listOf(Cyan, Color(0xFF6A5CFF), Magenta, Color(0xFF3DDC84))
        val amplitude = size.height * (0.12f + level.coerceIn(0f, 1f) * 0.32f)
        colors.forEachIndexed { index, color ->
            val path = Path()
            val shift = phase + index * 0.7f
            var x = 0f
            path.moveTo(0f, size.height / 2f)
            while (x <= size.width) {
                val y = size.height / 2f + sin((x / size.width) * 4f * PI.toFloat() + shift) * amplitude * (1f - index * 0.12f)
                path.lineTo(x, y)
                x += 8f
            }
            drawPath(path, color = color.copy(alpha = 0.9f), style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    title: String,
    selected: AppLanguage,
    onDismiss: () -> Unit,
    onPick: (AppLanguage) -> Unit,
) {
    AlertDialog(
        modifier = dialogInsets(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                LanguageSearchList(selectedCode = selected.code, onPick = onPick)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun TheirLanguageDialog(
    selected: AppLanguage?,
    mine: AppLanguage,
    onDismiss: () -> Unit,
    onPick: (AppLanguage?) -> Unit,
) {
    AlertDialog(
        modifier = dialogInsets(),
        onDismissRequest = onDismiss,
        title = { Text("Their language") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                val autoSelected = selected == null
                Text(
                    text = "Auto",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (autoSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable { onPick(null) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Your speech uses the last detected language. Spanish until someone speaks.",
                    color = Color(0xFF9AA6C2),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                LanguageSearchList(
                    selectedCode = selected?.code,
                    excludeCode = mine.code,
                    onPick = { onPick(it) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(null) }) { Text("Use Auto") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateDialog(
    kind: UpdateDialogKind,
    title: String,
    notes: String?,
    progress: String?,
    progressFraction: Float?,
    failed: Boolean,
    downloading: Boolean,
    browserUrl: String?,
    onDownload: () -> Unit,
    onDownloadInBrowser: () -> Unit,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    onRetry: () -> Unit,
) {
    val spec = UpdateDialogSpec.of(kind)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = spec.dismissible,
            dismissOnClickOutside = spec.dismissible,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            modifier = dialogInsets().fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF152038),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                if (kind == UpdateDialogKind.CHECKING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = Color(0xFF3DDCFF),
                        strokeWidth = 3.dp,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (!notes.isNullOrBlank() && kind != UpdateDialogKind.UP_TO_DATE && kind != UpdateDialogKind.CHECKING) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(notes, color = Color(0xFFD5DCF0), fontSize = 13.sp)
                    }
                }
                if (!progress.isNullOrBlank()) {
                    Text(
                        progress,
                        color = if (failed) Color(0xFFFFB4AB) else Color(0xFF3DDCFF),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(8.dp))
                    if (progressFraction != null) {
                        LinearProgressIndicator(
                            progress = { progressFraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF3DDCFF),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF3DDCFF),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    spec.buttons.forEach { label ->
                        if (label == "Download in browser" && browserUrl.isNullOrBlank()) return@forEach
                        TextButton(
                            onClick = {
                                when (label) {
                                    "Download update", "Install update" -> onDownload()
                                    "Retry" -> onRetry()
                                    "Download in browser" -> onDownloadInBrowser()
                                    "Cancel" -> if (kind == UpdateDialogKind.DOWNLOADING) onCancel() else onDismiss()
                                    "Hide" -> onHide()
                                    else -> onDismiss()
                                }
                            },
                        ) { Text(label) }
                    }
                }
            }
        }
    }
}

@Composable
private fun dialogInsets(): Modifier =
    Modifier
        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.navigationBars).union(WindowInsets.ime))
        .padding(horizontal = 8.dp, vertical = 8.dp)

private fun theirPillText(state: TranslatorUiState): String {
    val override = state.theirOverride
    if (override != null) return "Their · ${languageFlag(override.code)} ${override.englishName}"
    return autoPillText(state.detectedLanguageLabel)
}

private fun autoPillText(label: String): String {
    val detected = label.removePrefix("Auto · ").removePrefix("Auto").trim()
    if (detected.isEmpty()) return "Auto"
    val language = Languages.all.firstOrNull { it.nativeName == detected || it.englishName == detected }
    val flag = language?.let { languageFlag(it.code) } ?: "🌐"
    return "Auto · $flag $detected"
}

private fun liveStatus(state: TranslatorUiState): String {
    val mode = when {
        state.interrupted -> "Interrupted"
        state.phase == SessionPhase.SPEAKING -> "Speaking..."
        state.running -> "Listening..."
        else -> "Tap Mic to start"
    }
    return "LIVE MODE · $mode"
}

@Preview(showBackground = true, backgroundColor = 0xFF070B16, widthDp = 412, heightDp = 915)
@Composable
private fun IdlePreview() {
    LiveTranslatorTheme {
        TranslatorScreen(
            state = TranslatorUiState(
                mikaReady = true,
                voiceNote = "Mika Jasmine is speaking. Cantonese, Lingala, Kikongo, and Tshiluba are experimental, so the text stays on screen.",
            ),
            onStartStop = {},
            onPickMine = {},
            onPickTheir = {},
            onCycleMode = {},
            onTestVoice = {},
            onFixVoice = {},
            onTranslateText = {},
            onCamera = {},
            onReplay = {},
            onOffline = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B16, widthDp = 412, heightDp = 915)
@Composable
private fun ConversationPreview() {
    LiveTranslatorTheme {
        TranslatorScreen(
            state = TranslatorUiState(
                budsConnected = true,
                effectiveMode = AudioMode.BOTH,
                running = true,
                mikaReady = true,
                voiceNote = "Mika Jasmine is speaking. Cantonese, Lingala, Kikongo, and Tshiluba are experimental, so the text stays on screen.",
                phase = SessionPhase.LISTENING,
                turn = ConversationTurn.YOU,
                detectedLanguageLabel = "Auto · Español",
                voiceLevel = 0.7f,
                lines = listOf(
                    ConversationLine(1, ConversationTurn.YOU, "Excuse me, where is the nearest train station?", "Disculpe, ¿dónde está la estación de tren más cercana?"),
                    ConversationLine(2, ConversationTurn.THEM, "Está a dos calles.", "It is two streets away."),
                ),
            ),
            onStartStop = {},
            onPickMine = {},
            onPickTheir = {},
            onCycleMode = {},
            onTestVoice = {},
            onFixVoice = {},
            onTranslateText = {},
            onCamera = {},
            onReplay = {},
            onOffline = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B16, widthDp = 412, heightDp = 915)
@Composable
private fun TheirOverridePreview() {
    LiveTranslatorTheme {
        TranslatorScreen(
            state = TranslatorUiState(
                theirOverride = Languages.byCode("fr"),
                mikaReady = true,
                voiceNote = "Mika Jasmine is speaking. Cantonese, Lingala, Kikongo, and Tshiluba are experimental, so the text stays on screen.",
                detectedLanguageLabel = "Auto · Español",
            ),
            onStartStop = {},
            onPickMine = {},
            onPickTheir = {},
            onCycleMode = {},
            onTestVoice = {},
            onFixVoice = {},
            onTranslateText = {},
            onCamera = {},
            onReplay = {},
            onOffline = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070B16, widthDp = 412, heightDp = 915)
@Composable
private fun VoiceUnavailablePreview() {
    LiveTranslatorTheme {
        TranslatorScreen(
            state = TranslatorUiState(
                mikaReady = true,
                voiceNote = "Mika Jasmine is speaking. Cantonese, Lingala, Kikongo, and Tshiluba are experimental, so the text stays on screen.",
                voiceMessage = "voice unavailable for this language",
                detectedLanguageLabel = "Auto · 廣東話",
                lines = listOf(
                    ConversationLine(1, ConversationTurn.YOU, "Where is the ferry?", "渡輪喺邊度？"),
                    ConversationLine(2, ConversationTurn.THEM, "喺前面。", "It is ahead."),
                ),
            ),
            onStartStop = {},
            onPickMine = {},
            onPickTheir = {},
            onCycleMode = {},
            onTestVoice = {},
            onFixVoice = {},
            onTranslateText = {},
            onCamera = {},
            onReplay = {},
            onOffline = {},
        )
    }
}
