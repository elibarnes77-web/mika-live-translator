package com.livetranslator.app.session

import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.ConversationTurn
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.Languages

enum class SessionPhase {
    IDLE,
    PREPARING,
    LISTENING,
    TRANSLATING,
    SPEAKING,
    ERROR,
}

data class ConversationLine(
    val id: Long,
    val turn: ConversationTurn,
    val original: String,
    val translation: String,
    val sourceCode: String = "",
    val targetCode: String = "",
    val englishRepeat: String = "",
)

data class TranslatorUiState(
    val pair: LanguagePair = LanguagePair(Languages.english, Languages.spanish),
    val modeOverride: AudioMode = AudioMode.AUTO,
    val effectiveMode: AudioMode = AudioMode.PHONE,
    val budsConnected: Boolean = false,
    val running: Boolean = false,
    val phase: SessionPhase = SessionPhase.IDLE,
    val turn: ConversationTurn = ConversationTurn.OPEN,
    val status: String = "Tap Start and just talk",
    val liveTranscript: String = "",
    val lastHeard: String = "",
    val lastTranslation: String = "",
    val lastHeardLanguage: String = "",
    val lastTranslationLanguage: String = "",
    val error: String? = null,
    val interrupted: Boolean = false,
    val needsVoiceInstall: Boolean = false,
    val voiceMessage: String? = null,
    val voiceLevel: Float = 0f,
    val lines: List<ConversationLine> = emptyList(),
    val detectedLanguageLabel: String = "Auto",
    val theirOverride: AppLanguage? = null,
    val mikaReady: Boolean = false,
    val voiceNote: String = "Mika's voice is starting.",
    val repeatEnglish: Boolean = false,
)
