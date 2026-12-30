package com.livetranslator.app.domain

enum class InterruptAction { NONE, DUCK, STOP_AND_LISTEN }

object InterruptLogic {
    fun onVad(
        event: VadEvent,
        ttsPlaying: Boolean,
        looksLikeEcho: Boolean,
    ): InterruptAction {
        if (!ttsPlaying || looksLikeEcho) return InterruptAction.NONE
        return when (event) {
            VadEvent.SPEECH_START -> InterruptAction.STOP_AND_LISTEN
            VadEvent.SPEECH_CONTINUE -> InterruptAction.DUCK
            else -> InterruptAction.NONE
        }
    }

    fun shouldDropTranscript(
        heard: String,
        recentlySpoken: List<String>,
        ttsPlaying: Boolean,
        bargeInActive: Boolean,
    ): Boolean {
        if (heard.isBlank()) return true
        // Keep listening during TTS. Drop the transcript only when it matches
        // the phrase the app just spoke.
        return EchoGuard.looksLikeSelfSpeech(heard, recentlySpoken) &&
            (ttsPlaying || bargeInActive || recentlySpoken.isNotEmpty())
    }
}
