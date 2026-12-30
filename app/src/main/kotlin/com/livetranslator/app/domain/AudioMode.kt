package com.livetranslator.app.domain

enum class AudioMode {
    AUTO,
    PHONE,
    BUDS,
    BOTH,
    ;

    val chipLabel: String
        get() = when (this) {
            AUTO -> "Auto"
            PHONE -> "Phone"
            BUDS -> "Buds"
            BOTH -> "Both"
        }
}

enum class MicSource { PHONE, BUDS }

enum class SpeakerSink { PHONE, BUDS }

enum class ConversationTurn { OPEN, YOU, THEM }

data class RoutePlan(
    val mic: MicSource,
    val speaker: SpeakerSink,
    val expectedLanguageCode: String?,
    val turn: ConversationTurn,
)

object AudioModeResolver {
    fun effectiveMode(
        budsConnected: Boolean,
        override: AudioMode,
    ): AudioMode {
        if (!budsConnected) return AudioMode.PHONE
        return when (override) {
            AudioMode.AUTO -> AudioMode.BOTH
            else -> override
        }
    }

    fun nextOverride(
        budsConnected: Boolean,
        currentOverride: AudioMode,
    ): AudioMode {
        if (!budsConnected) return AudioMode.AUTO
        val cycle = listOf(AudioMode.AUTO, AudioMode.BOTH, AudioMode.BUDS, AudioMode.PHONE)
        val index = cycle.indexOf(currentOverride).let { if (it < 0) 0 else it }
        return cycle[(index + 1) % cycle.size]
    }

    fun routeFor(
        mode: AudioMode,
        turn: ConversationTurn,
        pair: LanguagePair,
    ): RoutePlan {
        return when (mode) {
            AudioMode.PHONE, AudioMode.AUTO -> RoutePlan(
                mic = MicSource.PHONE,
                speaker = SpeakerSink.PHONE,
                expectedLanguageCode = null,
                turn = ConversationTurn.OPEN,
            )
            AudioMode.BUDS -> RoutePlan(
                mic = MicSource.BUDS,
                speaker = SpeakerSink.BUDS,
                expectedLanguageCode = null,
                turn = ConversationTurn.OPEN,
            )
            AudioMode.BOTH -> when (turn) {
                ConversationTurn.THEM -> RoutePlan(
                    mic = MicSource.PHONE,
                    speaker = SpeakerSink.BUDS,
                    expectedLanguageCode = pair.theirs.code,
                    turn = ConversationTurn.THEM,
                )
                else -> RoutePlan(
                    mic = MicSource.BUDS,
                    speaker = SpeakerSink.PHONE,
                    expectedLanguageCode = pair.mine.code,
                    turn = ConversationTurn.YOU,
                )
            }
        }
    }

    fun nextTurn(mode: AudioMode, current: ConversationTurn): ConversationTurn {
        if (mode != AudioMode.BOTH) return ConversationTurn.OPEN
        return if (current == ConversationTurn.THEM) ConversationTurn.YOU else ConversationTurn.THEM
    }

    fun startingTurn(mode: AudioMode): ConversationTurn =
        if (mode == AudioMode.BOTH) ConversationTurn.YOU else ConversationTurn.OPEN

    fun liveMics(mode: AudioMode): List<MicSource> = when (mode) {
        AudioMode.PHONE, AudioMode.AUTO -> listOf(MicSource.PHONE)
        AudioMode.BUDS -> listOf(MicSource.BUDS)
        AudioMode.BOTH -> listOf(MicSource.BUDS, MicSource.PHONE)
    }

    fun liveSpeaker(mode: AudioMode, pair: LanguagePair, spokenLanguageCode: String?): SpeakerSink {
        return when (mode) {
            AudioMode.PHONE, AudioMode.AUTO -> SpeakerSink.PHONE
            AudioMode.BUDS -> SpeakerSink.BUDS
            AudioMode.BOTH -> {
                val spoken = Languages.normalize(spokenLanguageCode)
                if (spoken == pair.theirs.code) SpeakerSink.BUDS else SpeakerSink.PHONE
            }
        }
    }

    fun turnForLanguage(pair: LanguagePair, spokenLanguageCode: String?): ConversationTurn {
        val spoken = Languages.normalize(spokenLanguageCode) ?: return ConversationTurn.OPEN
        return when (spoken) {
            pair.mine.code -> ConversationTurn.YOU
            pair.theirs.code -> ConversationTurn.THEM
            else -> ConversationTurn.OPEN
        }
    }
}
