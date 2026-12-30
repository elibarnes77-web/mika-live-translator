package com.livetranslator.app.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class SpeechPlayer(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var player: MediaPlayer? = null

    suspend fun prepare() {
        if (tts != null) return
        tts = suspendCancellableCoroutine { cont ->
            lateinit var engine: TextToSpeech
            engine = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    if (cont.isActive) cont.resume(engine)
                } else if (cont.isActive) {
                    cont.resumeWithException(IllegalStateException("Text-to-speech is not available on this phone."))
                }
            }
            cont.invokeOnCancellation { engine.shutdown() }
        }
    }

    suspend fun speak(text: String, locale: Locale, output: AudioDeviceInfo?) {
        prepare()
        val engine = tts ?: return
        val languageResult = engine.setLanguage(locale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.language = Locale.US
        }
        val file = File(appContext.cacheDir, "tts-${UUID.randomUUID()}.wav")
        try {
            synthesize(engine, text, file)
            play(file, output)
        } finally {
            file.delete()
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        tts?.stop()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }

    private suspend fun synthesize(engine: TextToSpeech, text: String, file: File) {
        val utteranceId = UUID.randomUUID().toString()
        val done = CompletableDeferred<Unit>()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                done.complete(Unit)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                done.completeExceptionally(IllegalStateException("Could not create the spoken translation."))
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                done.completeExceptionally(IllegalStateException("Could not create the spoken translation."))
            }
        })
        val result = engine.synthesizeToFile(text, null, file, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            error("Could not create the spoken translation.")
        }
        done.await()
    }

    private suspend fun play(file: File, output: AudioDeviceInfo?) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val mediaPlayer = MediaPlayer()
            player = mediaPlayer
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mediaPlayer.setDataSource(file.absolutePath)
            if (output != null) {
                mediaPlayer.preferredDevice = output
            }
            mediaPlayer.setOnCompletionListener {
                it.release()
                if (player === it) player = null
                if (cont.isActive) cont.resume(Unit)
            }
            mediaPlayer.setOnErrorListener { mp, _, _ ->
                mp.release()
                if (player === mp) player = null
                if (cont.isActive) cont.resume(Unit)
                true
            }
            cont.invokeOnCancellation {
                runCatching { mediaPlayer.stop() }
                mediaPlayer.release()
                if (player === mediaPlayer) player = null
            }
            mediaPlayer.prepare()
            mediaPlayer.start()
        }
    }
}
