package com.livetranslator.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.ConversationTurn
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.session.ConversationLine
import com.livetranslator.app.session.SessionPhase
import com.livetranslator.app.session.TranslatorUiState
import com.livetranslator.app.ui.theme.LiveTranslatorTheme
import com.livetranslator.app.ui.theme.Space

private enum class LanguageSide { MINE, THEIRS }

@Composable
fun TranslatorScreen(
    state: TranslatorUiState,
    onStartStop: () -> Unit,
    onSwap: () -> Unit,
    onPickMine: (AppLanguage) -> Unit,
    onPickTheirs: (AppLanguage) -> Unit,
    onCycleMode: () -> Unit,
    onTestVoice: () -> Unit,
    onFixVoice: () -> Unit,
) {
    var picking by remember { mutableStateOf<LanguageSide?>(null) }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = Space.lg)
            .padding(top = Space.xxl, bottom = Space.md),
    ) {
        TopBar(
            state = state,
            onMine = { if (!state.running) picking = LanguageSide.MINE },
            onTheirs = { if (!state.running) picking = LanguageSide.THEIRS },
            onSwap = { if (!state.running) onSwap() },
            onCycleMode = onCycleMode,
        )
        Spacer(Modifier.height(Space.md))
        StatusLine(state)
        Spacer(Modifier.height(Space.md))
        ConversationList(
            lines = state.lines,
            listState = listState,
            modifier = Modifier.weight(1f),
        )
        AnimatedVisibility(visible = state.needsVoiceInstall || state.error != null, enter = fadeIn(), exit = fadeOut()) {
            Column {
                Spacer(Modifier.height(Space.sm))
                Notice(
                    message = state.error ?: state.voiceMessage ?: "A speech voice is missing.",
                    showFix = state.needsVoiceInstall,
                    onFix = onFixVoice,
                )
            }
        }
        Spacer(Modifier.height(Space.md))
        MicButton(
            running = state.running,
            level = state.voiceLevel,
            listening = state.phase == SessionPhase.LISTENING,
            onClick = onStartStop,
        )
        TextButton(
            onClick = onTestVoice,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Space.touch),
        ) {
            Text("Test voice", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    picking?.let { side ->
        LanguagePickerDialog(
            selected = if (side == LanguageSide.MINE) state.pair.mine else state.pair.theirs,
            onDismiss = { picking = null },
            onPick = { language ->
                if (side == LanguageSide.MINE) onPickMine(language) else onPickTheirs(language)
                picking = null
            },
        )
    }
}

@Composable
private fun TopBar(
    state: TranslatorUiState,
    onMine: () -> Unit,
    onTheirs: () -> Unit,
    onSwap: () -> Unit,
    onCycleMode: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = Space.touch)
                .clip(RoundedCornerShape(Space.xl))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LanguagePill(state.pair.mine, onMine)
            Text(
                text = "⇄",
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onSwap)
                    .padding(Space.xs)
                    .semantics { contentDescription = "Swap languages" },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            LanguagePill(state.pair.theirs, onTheirs)
        }
        Text(
            text = if (state.modeOverride == AudioMode.AUTO) state.effectiveMode.chipLabel else state.modeOverride.chipLabel,
            modifier = Modifier
                .heightIn(min = Space.touch)
                .clip(RoundedCornerShape(Space.lg))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = state.budsConnected, onClick = onCycleMode)
                .padding(horizontal = Space.md, vertical = Space.sm),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LanguagePill(language: AppLanguage, onClick: () -> Unit) {
    Text(
        text = "${languageFlag(language.code)}  ${language.nativeName}",
        modifier = Modifier
            .clip(RoundedCornerShape(Space.lg))
            .clickable(onClick = onClick)
            .padding(horizontal = Space.sm, vertical = Space.sm),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun StatusLine(state: TranslatorUiState) {
    val label = when {
        state.interrupted -> "Interrupted"
        state.turn == ConversationTurn.YOU -> "You"
        state.turn == ConversationTurn.THEM -> "Them"
        else -> state.status
    }
    Text(
        text = if (state.interrupted || state.turn != ConversationTurn.OPEN) "$label  ·  ${state.status}" else state.status,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ConversationList(
    lines: List<ConversationLine>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = "Your conversation will appear here",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
        contentPadding = PaddingValues(vertical = Space.xs),
    ) {
        items(lines, key = { it.id }) { line ->
            ChatBubble(line)
        }
    }
}

@Composable
private fun ChatBubble(line: ConversationLine) {
    val mine = line.turn != ConversationTurn.THEM
    val bubble = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val onBubble = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = Space.lg,
                        topEnd = Space.lg,
                        bottomStart = if (mine) Space.lg else Space.xs,
                        bottomEnd = if (mine) Space.xs else Space.lg,
                    ),
                )
                .background(bubble)
                .padding(Space.md),
        ) {
            Text(
                text = if (mine) "You" else "Them",
                style = MaterialTheme.typography.labelLarge,
                color = onBubble.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(Space.xxs))
            Text(
                text = line.original,
                style = MaterialTheme.typography.bodyMedium,
                color = onBubble.copy(alpha = 0.78f),
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = line.translation.ifBlank { "…" },
                style = MaterialTheme.typography.headlineMedium,
                color = onBubble,
            )
        }
    }
}

@Composable
private fun MicButton(
    running: Boolean,
    level: Float,
    listening: Boolean,
    onClick: () -> Unit,
) {
    val pulse = rememberInfiniteTransition(label = "mic")
    val idlePulse by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (listening) 1.04f else 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "idle",
    )
    val voiceScale by animateFloatAsState(
        targetValue = 1f + (level * 0.18f),
        animationSpec = tween(120),
        label = "voice",
    )
    val color by animateColorAsState(
        targetValue = if (running) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        label = "micColor",
    )
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(Space.start + Space.xl)
                .scale(if (running) voiceScale * idlePulse else 1f)
                .clip(CircleShape)
                .background(color)
                .clickable(onClick = onClick)
                .semantics {
                    role = Role.Button
                    contentDescription = if (running) "Stop translating" else "Start translating"
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(Space.start)) {
                val ink = if (running) {
                    androidx.compose.ui.graphics.Color(0xFFFFF4F2)
                } else {
                    androidx.compose.ui.graphics.Color(0xFF003734)
                }
                if (running) {
                    drawCircle(color = ink.copy(alpha = 0.18f + level * 0.35f), radius = size.minDimension * (0.28f + level * 0.16f))
                    drawRoundRect(
                        color = ink,
                        topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.38f, size.height * 0.38f),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.24f, size.height * 0.24f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f),
                    )
                } else {
                    val micWidth = size.width * 0.18f
                    val micHeight = size.height * 0.30f
                    drawRoundRect(
                        color = ink,
                        topLeft = androidx.compose.ui.geometry.Offset((size.width - micWidth) / 2f, size.height * 0.22f),
                        size = androidx.compose.ui.geometry.Size(micWidth, micHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(micWidth / 2f, micWidth / 2f),
                    )
                    drawArc(
                        color = ink,
                        startAngle = 10f,
                        sweepAngle = 160f,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.32f, size.height * 0.34f),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.36f, size.height * 0.30f),
                        style = Stroke(width = 7f, cap = StrokeCap.Round),
                    )
                    drawLine(
                        color = ink,
                        start = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.64f),
                        end = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.74f),
                        strokeWidth = 7f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = ink,
                        start = androidx.compose.ui.geometry.Offset(size.width * 0.38f, size.height * 0.74f),
                        end = androidx.compose.ui.geometry.Offset(size.width * 0.62f, size.height * 0.74f),
                        strokeWidth = 7f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
private fun Notice(message: String, showFix: Boolean, onFix: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Space.md))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(Space.md),
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        if (showFix) {
            TextButton(onClick = onFix, modifier = Modifier.heightIn(min = Space.touch)) {
                Text("Install voice")
            }
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    selected: AppLanguage,
    onDismiss: () -> Unit,
    onPick: (AppLanguage) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a language") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Languages.all.forEach { language ->
                    val selectedNow = language.code == selected.code
                    Text(
                        text = "${languageFlag(language.code)}  ${language.nativeName}",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Space.touch)
                            .clip(RoundedCornerShape(Space.sm))
                            .background(
                                if (selectedNow) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface,
                            )
                            .clickable { onPick(language) }
                            .padding(horizontal = Space.md, vertical = Space.sm),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selectedNow) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(Space.xs))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0D10, widthDp = 412, heightDp = 915)
@Composable
private fun IdlePreview() {
    LiveTranslatorTheme {
        TranslatorScreen(
            state = TranslatorUiState(),
            onStartStop = {},
            onSwap = {},
            onPickMine = {},
            onPickTheirs = {},
            onCycleMode = {},
            onTestVoice = {},
            onFixVoice = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0D10, widthDp = 412, heightDp = 915)
@Composable
private fun ConversationPreview() {
    LiveTranslatorTheme {
        TranslatorScreen(
            state = TranslatorUiState(
                budsConnected = true,
                effectiveMode = AudioMode.BOTH,
                running = true,
                phase = SessionPhase.LISTENING,
                turn = ConversationTurn.YOU,
                status = "You are speaking",
                voiceLevel = 0.6f,
                lines = listOf(
                    ConversationLine(1, ConversationTurn.YOU, "Where is the train station?", "¿Dónde está la estación de tren?"),
                    ConversationLine(2, ConversationTurn.THEM, "Está a dos calles.", "It is two streets away."),
                ),
            ),
            onStartStop = {},
            onSwap = {},
            onPickMine = {},
            onPickTheirs = {},
            onCycleMode = {},
            onTestVoice = {},
            onFixVoice = {},
        )
    }
}
