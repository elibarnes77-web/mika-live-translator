package com.livetranslator.app.domain

object EchoDetector {
    fun looksLikeEcho(
        ttsPlaying: Boolean,
        msSinceTtsStart: Long,
        rms: Float,
        onsetGuardMs: Long = 350L,
        strongSpeechRms: Float = 2400f,
    ): Boolean {
        if (!ttsPlaying) return false
        return msSinceTtsStart < onsetGuardMs && rms < strongSpeechRms
    }
}
