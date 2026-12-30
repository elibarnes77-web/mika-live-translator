package com.livetranslator.app.speech

import android.content.Context
import com.livetranslator.app.audio.ContinuousCapture
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.domain.VadEvent
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class SpeechResult(
    val text: String,
    val languageCode: String?,
    val isFinal: Boolean,
)

class SpeechEngine(
    context: Context,
    private val whisper: WhisperEngine,
) {
    private val capture = ContinuousCapture()
    private val worker = Executors.newSingleThreadExecutor()
    private val running = AtomicBoolean(false)
    private var lastMics: List<Pair<MicSource, android.media.AudioDeviceInfo?>> = emptyList()

    var onPartial: ((SpeechResult) -> Unit)? = null
    var onFinal: ((SpeechResult) -> Unit)? = null
    var onVad: ((MicSource, VadEvent, Float) -> Unit)? = null
    var onLevel: ((Float) -> Unit)? = null
    var onLanguage: ((String) -> Unit)? = null

    fun isAvailable(): Boolean = true

    fun start(
        mics: List<Pair<MicSource, android.media.AudioDeviceInfo?>>,
        languageTag: String?,
        allowedTags: List<String>,
    ): Boolean {
        lastMics = mics
        capture.onVad = { source, event, rms -> onVad?.invoke(source, event, rms) }
        capture.onLevel = { rms -> onLevel?.invoke(rms) }
        capture.onUtterance = { pcm -> recognize(pcm) }
        if (!capture.start(mics)) return false
        running.set(true)
        return true
    }

    fun setTtsPlaying(playing: Boolean) {
        capture.ttsPlaying = playing
        if (!playing) capture.bargeInActive = false
    }

    fun markBargeIn() {
        capture.bargeInActive = true
        capture.flushBargeInAudio()
    }

    fun ensureCapture() {
        if (!running.get() || lastMics.isEmpty()) return
        if (capture.isHealthy()) return
        capture.onVad = { source, event, rms -> onVad?.invoke(source, event, rms) }
        capture.onLevel = { rms -> onLevel?.invoke(rms) }
        capture.onUtterance = { pcm -> recognize(pcm) }
        capture.start(lastMics)
    }

    fun stop() {
        running.set(false)
        capture.stop()
    }

    fun destroy() {
        stop()
        worker.shutdownNow()
    }

    private fun recognize(pcm: ShortArray) {
        if (!running.get() || pcm.size < 1600) return
        worker.execute {
            if (!running.get()) return@execute
            val heard = runCatching { whisper.transcribe(pcm) }.getOrElse { WhisperHeard("", null) }
            if (!running.get()) return@execute
            heard.languageCode?.let { onLanguage?.invoke(it) }
            if (heard.text.isNotBlank()) {
                onFinal?.invoke(SpeechResult(heard.text, heard.languageCode, isFinal = true))
            }
        }
    }
}
