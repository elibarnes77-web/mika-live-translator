package com.livetranslator.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.ConversationTurn
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.Languages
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
) {
    var picking by remember { mutableStateOf<LanguageSide?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = Space.lg)
            .padding(top = Space.xxl, bottom = Space.lg),
    ) {
        Header(
            budsConnected = state.budsConnected,
            mode = state.effectiveMode,
            override = state.modeOverride,
            onCycleMode = onCycleMode,
        )
        Spacer(Modifier.height(Space.lg))
        LanguageRow(
            pair = state.pair,
            enabled = !state.running,
            onMine = { picking = LanguageSide.MINE },
            onTheirs = { picking = LanguageSide.THEIRS },
            onSwap = onSwap,
        )
        Spacer(Modifier.height(Space.lg))
        StatusBlock(state)
        Spacer(Modifier.height(Space.md))
        TranscriptBlock(
            state = state,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.height(Space.md))
        StartStopButton(running = state.running, onClick = onStartStop)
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
private fun Header(
    budsConnected: Boolean,
    mode: AudioMode,
    override: AudioMode,
    onCycleMode: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Live Translator",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = if (budsConnected) "Buds connected" else "Using this phone",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ModeChip(
            label = if (override == AudioMode.AUTO) mode.chipLabel else override.chipLabel,
            enabled = budsConnected,
            onClick = onCycleMode,
        )
    }
}

@Composable
private fun ModeChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Space.lg)
    Surface(
        modifier = Modifier
            .heightIn(min = Space.touch)
            .clip(shape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics {
                role = Role.Button
                contentDescription = "Audio mode $label"
            },
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = shape,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.sm),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun LanguageRow(
    pair: LanguagePair,
    enabled: Boolean,
    onMine: () -> Unit,
    onTheirs: () -> Unit,
    onSwap: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        LanguageCard(
            caption = "You",
            language = pair.mine,
            enabled = enabled,
            onClick = onMine,
            modifier = Modifier.weight(1f),
        )
        SwapButton(enabled = enabled, onClick = onSwap)
        LanguageCard(
            caption = "Them",
            language = pair.theirs,
            enabled = enabled,
            onClick = onTheirs,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun LanguageCard(
    caption: String,
    language: AppLanguage,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(Space.lg)
    Column(
        modifier = modifier
            .heightIn(min = 88.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(Space.md)
            .semantics {
                role = Role.Button
                contentDescription = "$caption language ${language.englishName}"
            },
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = caption,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = language.nativeName,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SwapButton(enabled: Boolean, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(Space.touch)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = "Swap languages"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.15f, size.height * 0.35f), Offset(size.width * 0.85f, size.height * 0.35f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.62f, size.height * 0.18f), Offset(size.width * 0.85f, size.height * 0.35f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.85f, size.height * 0.65f), Offset(size.width * 0.15f, size.height * 0.65f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, Offset(size.width * 0.38f, size.height * 0.82f), Offset(size.width * 0.15f, size.height * 0.65f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun StatusBlock(state: TranslatorUiState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ListeningOrb(active = state.phase == SessionPhase.LISTENING, speaking = state.phase == SessionPhase.SPEAKING)
        Spacer(Modifier.height(Space.md))
        AnimatedContent(
            targetState = state.status,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "status",
        ) { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.titleMedium,
                color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ListeningOrb(active: Boolean, speaking: Boolean) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val scale by pulse.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "scale",
    )
    val ring by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "ring",
    )
    val color by animateColorAsState(
        targetValue = when {
            active -> MaterialTheme.colorScheme.primary
            speaking -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.outline
        },
        label = "orbColor",
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(108.dp)) {
        if (active) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    color = color.copy(alpha = (1f - ring) * 0.45f),
                    radius = size.minDimension / 2f * ring,
                    style = Stroke(width = 6.dp.toPx()),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(72.dp)
                .scale(if (active) scale else 1f)
                .clip(CircleShape)
                .background(color.copy(alpha = if (active || speaking) 0.22f else 0.12f))
                .border(2.dp, color, CircleShape),
        )
    }
}

@Composable
private fun TranscriptBlock(state: TranslatorUiState, modifier: Modifier = Modifier) {
    val heard = state.liveTranscript.ifBlank { state.lastHeard }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        PhraseCard(
            label = state.lastHeardLanguage.ifBlank { "Heard" },
            text = heard.ifBlank { "What you say will appear here" },
            emphasized = false,
            placeholder = heard.isBlank(),
        )
        PhraseCard(
            label = state.lastTranslationLanguage.ifBlank { "Translation" },
            text = state.lastTranslation.ifBlank { "The translation will appear here" },
            emphasized = true,
            placeholder = state.lastTranslation.isBlank(),
        )
    }
}

@Composable
private fun PhraseCard(
    label: String,
    text: String,
    emphasized: Boolean,
    placeholder: Boolean,
) {
    val shape = RoundedCornerShape(Space.lg)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .padding(Space.md),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = text,
            style = MaterialTheme.typography.headlineMedium,
            color = when {
                placeholder -> MaterialTheme.colorScheme.onSurfaceVariant
                emphasized -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun StartStopButton(running: Boolean, onClick: () -> Unit) {
    val container by animateColorAsState(
        targetValue = if (running) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        label = "startColor",
    )
    val content by animateColorAsState(
        targetValue = if (running) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
        label = "startContent",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Space.start)
            .clip(RoundedCornerShape(Space.xl))
            .background(container)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = if (running) "Stop translating" else "Start translating"
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (running) "Stop" else "Start",
            style = MaterialTheme.typography.headlineMedium,
            color = content,
        )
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
                        text = "${language.nativeName}  ·  ${language.englishName}",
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
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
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
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0D10, widthDp = 412, heightDp = 915)
@Composable
private fun ListeningPreview() {
    LiveTranslatorTheme {
        TranslatorScreen(
            state = TranslatorUiState(
                budsConnected = true,
                effectiveMode = AudioMode.BOTH,
                running = true,
                phase = SessionPhase.LISTENING,
                turn = ConversationTurn.YOU,
                status = "Your turn — speak into your Buds",
                liveTranscript = "Where is the train station?",
                lastTranslation = "¿Dónde está la estación de tren?",
                lastHeardLanguage = "English",
                lastTranslationLanguage = "Español",
            ),
            onStartStop = {},
            onSwap = {},
            onPickMine = {},
            onPickTheirs = {},
            onCycleMode = {},
        )
    }
}
