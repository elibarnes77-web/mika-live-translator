package com.livetranslator.app.domain

data class VadSample(
    val rms: Float,
    val timestampMs: Long,
)

enum class VadEvent { NONE, SPEECH_START, SPEECH_CONTINUE, SPEECH_END }

class VoiceActivityDetector(
    private val startThreshold: Float = 900f,
    private val bargeInThreshold: Float = 1600f,
    private val endThreshold: Float = 500f,
    private val startHoldMs: Long = 80L,
    private val endHoldMs: Long = 420L,
) {
    private var speaking = false
    private var aboveSince: Long? = null
    private var belowSince: Long? = null

    val isSpeaking: Boolean get() = speaking

    fun reset() {
        speaking = false
        aboveSince = null
        belowSince = null
    }

    fun accept(sample: VadSample, ttsPlaying: Boolean): VadEvent {
        val threshold = if (ttsPlaying) bargeInThreshold else startThreshold
        return if (!speaking) {
            if (sample.rms >= threshold) {
                val started = aboveSince ?: sample.timestampMs.also { aboveSince = it }
                if (sample.timestampMs - started >= startHoldMs) {
                    speaking = true
                    belowSince = null
                    VadEvent.SPEECH_START
                } else {
                    VadEvent.NONE
                }
            } else {
                aboveSince = null
                VadEvent.NONE
            }
        } else {
            if (sample.rms <= endThreshold) {
                val ended = belowSince ?: sample.timestampMs.also { belowSince = it }
                if (sample.timestampMs - ended >= endHoldMs) {
                    speaking = false
                    aboveSince = null
                    belowSince = null
                    VadEvent.SPEECH_END
                } else {
                    VadEvent.SPEECH_CONTINUE
                }
            } else {
                belowSince = null
                VadEvent.SPEECH_CONTINUE
            }
        }
    }
}
