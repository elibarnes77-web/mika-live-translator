package com.livetranslator.app.speech

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.livetranslator.app.audio.ContinuousCapture
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.domain.VadEvent
import java.util.concurrent.atomic.AtomicBoolean

data class SpeechResult(
    val text: String,
    val languageCode: String?,
    val isFinal: Boolean,
)

class SpeechEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val capture = ContinuousCapture()
    private var recognizer: SpeechRecognizer? = null
    private var downloadRecognizer: SpeechRecognizer? = null
    private var readPipe: ParcelFileDescriptor? = null
    private var writePipe: ParcelFileDescriptor? = null
    private var pipeOut: ParcelFileDescriptor.AutoCloseOutputStream? = null
    private val sessionOpen = AtomicBoolean(false)
    private val running = AtomicBoolean(false)
    private var allowedTags: List<String> = emptyList()
    private var languageTag: String? = null
    private var lastMics: List<Pair<MicSource, android.media.AudioDeviceInfo?>> = emptyList()
    @Volatile private var lastDetectedLanguage: String? = null

    var onPartial: ((SpeechResult) -> Unit)? = null
    var onFinal: ((SpeechResult) -> Unit)? = null
    var onVad: ((MicSource, VadEvent, Float) -> Unit)? = null
    var onLevel: ((Float) -> Unit)? = null
    var onLanguage: ((String) -> Unit)? = null
    @Volatile private var lastUtterance: ShortArray? = null

    fun takeUtterance(): ShortArray? {
        val pcm = lastUtterance
        lastUtterance = null
        return pcm
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun start(
        mics: List<Pair<MicSource, android.media.AudioDeviceInfo?>>,
        languageTag: String?,
        allowedTags: List<String>,
    ): Boolean {
        this.languageTag = languageTag
        this.allowedTags = allowedTags
        this.lastMics = mics
        lastDetectedLanguage = null
        capture.onVad = { source, event, rms -> onVad?.invoke(source, event, rms) }
        capture.onLevel = { rms -> onLevel?.invoke(rms) }
        capture.onUtterance = { pcm -> lastUtterance = pcm }
        if (!capture.start(mics)) return false
        running.set(true)
        mainHandler.post {
            prepareLanguageModels(allowedTags)
            startRecognizerSession()
        }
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
        capture.onUtterance = { pcm -> lastUtterance = pcm }
        if (capture.start(lastMics)) {
            capture.attachSink(pipeOut)
        }
    }

    fun stop() {
        running.set(false)
        sessionOpen.set(false)
        mainHandler.post {
            runCatching { recognizer?.cancel() }
            runCatching { recognizer?.destroy() }
            recognizer = null
            runCatching { downloadRecognizer?.destroy() }
            downloadRecognizer = null
            closePipe()
        }
        capture.stop()
    }

    fun destroy() = stop()

    private fun startRecognizerSession() {
        if (!captureRunning()) return
        closePipe()
        val speechRecognizer = createRecognizer()
        recognizer = speechRecognizer
        speechRecognizer.setRecognitionListener(listener)
        val intent = buildIntent()
        val piped = attachPipe(intent)
        sessionOpen.set(true)
        speechRecognizer.startListening(if (piped) intent else buildIntent())
        if (!piped) {
            // Recognizer owns the mic if piping is unavailable; capture still drives VAD.
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() {
            lastDetectedLanguage = null
        }
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
        override fun onLanguageDetection(results: Bundle) {
            rememberDetectedLanguage(results)
            if (Build.VERSION.SDK_INT >= 34) {
                val switchResult = results.getInt(
                    SpeechRecognizer.LANGUAGE_SWITCH_RESULT,
                    SpeechRecognizer.LANGUAGE_SWITCH_RESULT_NOT_ATTEMPTED,
                )
                if (switchResult == SpeechRecognizer.LANGUAGE_SWITCH_RESULT_SKIPPED_NO_MODEL) {
                    lastDetectedLanguage?.let { code ->
                        Languages.known(code)?.speechTag?.let { tag -> prepareLanguageModels(listOf(tag)) }
                    }
                }
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = firstResult(partialResults) ?: return
            onPartial?.invoke(SpeechResult(text, detectedLanguage(partialResults), isFinal = false))
        }

        override fun onResults(results: Bundle?) {
            val text = firstResult(results).orEmpty()
            onFinal?.invoke(SpeechResult(text, detectedLanguage(results), isFinal = true))
            restartSoon()
        }

        override fun onError(error: Int) {
            onFinal?.invoke(SpeechResult("", null, isFinal = true))
            restartSoon()
        }
    }

    private fun restartSoon() {
        sessionOpen.set(false)
        closePipe()
        mainHandler.postDelayed({
            if (captureRunning()) startRecognizerSession()
        }, 80)
    }

    private fun createRecognizer(replaceActive: Boolean = true): SpeechRecognizer {
        if (replaceActive) recognizer?.destroy()
        return if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)) {
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext) }.getOrElse {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
        } else {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }
    }

    private fun buildIntent(): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 700)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500)
            if (!languageTag.isNullOrBlank()) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            }
            // Android 14+ on-device recognition can identify the spoken language
            // from audio and switch models mid-conversation. A wide allow-list
            // lets a third language appear without any manual tap.
            if (Build.VERSION.SDK_INT >= 34) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE)
                if (allowedTags.isNotEmpty()) {
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                        ArrayList(allowedTags),
                    )
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                        ArrayList(allowedTags),
                    )
                }
            }
        }
    }

    private fun prepareLanguageModels(tags: List<String>) {
        if (Build.VERSION.SDK_INT < 33 || tags.isEmpty()) return
        val host = downloadRecognizer ?: createRecognizer(replaceActive = false).also { downloadRecognizer = it }
        tags.distinct().forEach { tag ->
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            }
            runCatching { host.triggerModelDownload(intent) }
                .onFailure { Log.w(TAG, "Could not request speech model for $tag", it) }
        }
    }

    private fun attachPipe(intent: Intent): Boolean {
        return try {
            val pipe = ParcelFileDescriptor.createPipe()
            readPipe = pipe[0]
            writePipe = pipe[1]
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, ContinuousCapture.SAMPLE_RATE)
            pipeOut = ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])
            capture.attachSink(pipeOut)
            true
        } catch (_: Exception) {
            closePipe()
            false
        }
    }

    private fun closePipe() {
        capture.attachSink(null)
        runCatching { pipeOut?.close() }
        pipeOut = null
        runCatching { readPipe?.close() }
        runCatching { writePipe?.close() }
        readPipe = null
        writePipe = null
    }

    private fun captureRunning(): Boolean = running.get()

    private fun firstResult(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun rememberDetectedLanguage(bundle: Bundle?) {
        val raw = if (Build.VERSION.SDK_INT >= 34) {
            bundle?.getString(SpeechRecognizer.DETECTED_LANGUAGE)
        } else {
            null
        } ?: bundle?.getString("language")
        val normalized = Languages.normalize(raw) ?: return
        lastDetectedLanguage = normalized
        onLanguage?.invoke(normalized)
    }

    private fun detectedLanguage(bundle: Bundle?): String? {
        rememberDetectedLanguage(bundle)
        return lastDetectedLanguage
    }

    companion object {
        private const val TAG = "LiveTranslator"
    }
}
