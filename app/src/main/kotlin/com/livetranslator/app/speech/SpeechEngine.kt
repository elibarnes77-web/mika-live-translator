package com.livetranslator.app.speech

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.livetranslator.app.domain.Languages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

data class SpeechResult(
    val text: String,
    val languageCode: String?,
)

class SpeechEngine(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var recorder: AudioRecord? = null
    private var writePipe: ParcelFileDescriptor? = null
    private val capturing = AtomicBoolean(false)

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    suspend fun listen(
        languageTag: String?,
        allowedTags: List<String>,
        preferredMic: AudioDeviceInfo?,
        onPartial: (String) -> Unit,
        onReady: () -> Unit,
    ): SpeechResult = withContext(Dispatchers.Main) {
        stopInternal()
        suspendCancellableCoroutine { cont ->
            val speechRecognizer = createRecognizer()
            recognizer = speechRecognizer
            val finished = AtomicBoolean(false)

            fun finish(result: SpeechResult) {
                if (!finished.compareAndSet(false, true)) return
                stopInternal()
                if (cont.isActive) cont.resume(result)
            }

            speechRecognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onReady()
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = firstResult(partialResults) ?: return
                    onPartial(text)
                }

                override fun onResults(results: Bundle?) {
                    val text = firstResult(results).orEmpty()
                    val lang = detectedLanguage(results)
                    finish(SpeechResult(text, lang))
                }

                override fun onError(error: Int) {
                    if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_CLIENT
                    ) {
                        finish(SpeechResult("", null))
                    } else {
                        finish(SpeechResult("", null))
                    }
                }

                override fun onLanguageDetection(results: Bundle) = Unit
            })

            val intent = buildIntent(languageTag, allowedTags)
            val piped = startPipedCapture(intent, preferredMic)
            if (!piped) {
                speechRecognizer.startListening(buildIntent(languageTag, allowedTags))
            }

            cont.invokeOnCancellation { stop() }
        }
    }

    fun stop() {
        mainHandler.post { stopInternal() }
    }

    fun destroy() {
        mainHandler.post {
            stopInternal()
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun createRecognizer(): SpeechRecognizer {
        recognizer?.destroy()
        val created = if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)) {
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext) }.getOrElse {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
        } else {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }
        recognizer = created
        return created
    }

    private fun buildIntent(languageTag: String?, allowedTags: List<String>): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            if (!languageTag.isNullOrBlank()) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            }
            if (allowedTags.size >= 2) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, ArrayList(allowedTags))
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                putStringArrayListExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    ArrayList(allowedTags),
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startPipedCapture(intent: Intent, preferredMic: AudioDeviceInfo?): Boolean {
        val speechRecognizer = recognizer ?: return false
        return try {
            val pipe = ParcelFileDescriptor.createPipe()
            val readSide = pipe[0]
            val writeSide = pipe[1]
            writePipe = writeSide
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readSide)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
            speechRecognizer.startListening(intent)

            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val record = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf * 4, SAMPLE_RATE * 2))
                .build()
            if (preferredMic != null) {
                record.preferredDevice = preferredMic
            }
            recorder = record
            capturing.set(true)
            record.startRecording()
            Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                val buffer = ByteArray(3200)
                val output = ParcelFileDescriptor.AutoCloseOutputStream(writeSide)
                try {
                    while (capturing.get()) {
                        val read = record.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            output.write(buffer, 0, read)
                        } else if (read < 0) {
                            break
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { output.close() }
                }
            }, "lt-mic").start()
            true
        } catch (_: Exception) {
            stopCaptureOnly()
            false
        }
    }

    private fun stopInternal() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.cancel() }
        stopCaptureOnly()
    }

    private fun stopCaptureOnly() {
        capturing.set(false)
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        runCatching { writePipe?.close() }
        writePipe = null
    }

    private fun firstResult(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun detectedLanguage(bundle: Bundle?): String? {
        val raw = bundle?.getString(SpeechRecognizer.DETECTED_LANGUAGE)
            ?: bundle?.getString("language")
        return Languages.normalize(raw)
    }

    companion object {
        private const val SAMPLE_RATE = 16000
    }
}
