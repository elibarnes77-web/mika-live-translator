package com.livetranslator.app.tts

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class SpeakResult(
    val spoken: Boolean,
    val engine: String?,
    val message: String? = null,
    val needsVoiceInstall: Boolean = false,
)

class SpeechPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private var tts: TextToSpeech? = null
    private var enginePackage: String? = null
    @Volatile var isPlaying: Boolean = false
        private set
    var lastError: String? = null
        private set
    var needsVoiceInstall: Boolean = false
        private set

    suspend fun prepare() {
        if (tts != null) return
        val engines = listOf(GOOGLE_TTS, SAMSUNG_TTS, null)
        var lastFailure: Exception? = null
        for (engine in engines) {
            try {
                val created = initEngine(engine)
                tts = created
                enginePackage = engine ?: created.defaultEngine
                Log.i(TAG, "TTS ready engine=$enginePackage")
                return
            } catch (error: Exception) {
                lastFailure = error
                Log.w(TAG, "TTS engine failed: $engine", error)
            }
        }
        throw lastFailure ?: IllegalStateException("Text-to-speech is not available on this phone.")
    }

    suspend fun ensureLanguage(locale: Locale): SpeakResult {
        prepare()
        val engine = tts ?: return SpeakResult(false, enginePackage, "Text-to-speech is not ready.", true)
        val availability = engine.isLanguageAvailable(locale)
        if (availability == TextToSpeech.LANG_MISSING_DATA || availability == TextToSpeech.LANG_NOT_SUPPORTED) {
            return fallbackLanguage(engine, locale, availability)
        }
        val set = engine.setLanguage(locale)
        if (set == TextToSpeech.LANG_MISSING_DATA || set == TextToSpeech.LANG_NOT_SUPPORTED) {
            return fallbackLanguage(engine, locale, set)
        }
        pickVoice(engine, locale)
        needsVoiceInstall = false
        return SpeakResult(true, enginePackage)
    }

    suspend fun speak(
        text: String,
        locale: Locale,
        attributes: AudioAttributes,
        voiceCallVolume: Boolean,
    ): SpeakResult {
        if (text.isBlank()) {
            lastError = "Nothing to speak."
            return SpeakResult(false, enginePackage, lastError)
        }
        prepare()
        val language = ensureLanguage(locale)
        if (!language.spoken) {
            lastError = language.message
            return language
        }
        val engine = tts ?: return SpeakResult(false, enginePackage, "Text-to-speech is not ready.")
        engine.setAudioAttributes(attributes)
        val volumeMessage = ensureAudibleVolume(voiceCallVolume)
        if (volumeMessage != null) {
            lastError = volumeMessage
            Log.e(TAG, volumeMessage)
            return SpeakResult(false, enginePackage, volumeMessage, language.needsVoiceInstall)
        }
        return try {
            speakDirect(text)
            lastError = null
            SpeakResult(true, enginePackage, language.message, language.needsVoiceInstall)
        } catch (directError: Exception) {
            lastError = directError.message ?: "Could not play the spoken translation."
            Log.e(TAG, "TextToSpeech.speak failed", directError)
            SpeakResult(false, enginePackage, lastError, needsVoiceInstall)
        }
    }

    fun duck() {
        // Live ducking is not available on TextToSpeech. Barge-in stops playback instead.
    }

    fun stop() {
        isPlaying = false
        tts?.stop()
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
    }

    fun installVoiceIntent(): Intent =
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun fallbackLanguage(engine: TextToSpeech, locale: Locale, reason: Int): SpeakResult {
        needsVoiceInstall = true
        val fallback = engine.setLanguage(Locale.US)
        Log.w(TAG, "Voice missing for $locale reason=$reason fallback=$fallback")
        if (fallback == TextToSpeech.LANG_MISSING_DATA || fallback == TextToSpeech.LANG_NOT_SUPPORTED) {
            return SpeakResult(false, enginePackage, "No speech voice is installed for ${locale.displayLanguage}.", true)
        }
        pickVoice(engine, Locale.US)
        return SpeakResult(true, enginePackage, "Using a fallback voice for ${locale.displayLanguage}.", true)
    }

    private suspend fun speakDirect(text: String) {
        val engine = tts ?: error("Text-to-speech is not ready.")
        val utteranceId = UUID.randomUUID().toString()
        val started = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isPlaying = true
                started.complete(Unit)
            }
            override fun onDone(utteranceId: String?) {
                isPlaying = false
                finished.complete(Unit)
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isPlaying = false
                finished.completeExceptionally(IllegalStateException("The phone could not speak that translation."))
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                isPlaying = false
                finished.completeExceptionally(IllegalStateException("The phone could not speak that translation. Code $errorCode"))
            }
        })
        val params = android.os.Bundle()
        val queued = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (queued != TextToSpeech.SUCCESS) {
            error("Text-to-speech rejected the phrase.")
        }
        try {
            withTimeout(1500) { started.await() }
        } catch (_: TimeoutCancellationException) {
            engine.stop()
            error("The speech engine never started playback.")
        }
        withTimeout(20_000) { finished.await() }
    }

    private suspend fun initEngine(engine: String?): TextToSpeech = suspendCancellableCoroutine { cont ->
        lateinit var created: TextToSpeech
        created = if (engine == null) {
            TextToSpeech(appContext) { status ->
                if (!cont.isActive) return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) cont.resume(created)
                else cont.resumeWithException(IllegalStateException("TTS init failed for default engine"))
            }
        } else {
            TextToSpeech(appContext, { status ->
                if (!cont.isActive) return@TextToSpeech
                if (status == TextToSpeech.SUCCESS) cont.resume(created)
                else cont.resumeWithException(IllegalStateException("TTS init failed for $engine"))
            }, engine)
        }
        cont.invokeOnCancellation { created.shutdown() }
    }

    private fun pickVoice(engine: TextToSpeech, locale: Locale) {
        val voices = engine.voices ?: return
        val match = voices.firstOrNull { voice ->
            !voice.isNetworkConnectionRequired &&
                voice.locale.language == locale.language &&
                voice.quality >= Voice.QUALITY_NORMAL
        } ?: voices.firstOrNull { it.locale.language == locale.language }
        if (match != null) engine.voice = match
    }

    private fun ensureAudibleVolume(voiceCallVolume: Boolean): String? {
        val stream = if (voiceCallVolume) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        val label = if (voiceCallVolume) "call" else "media"
        var current = audioManager.getStreamVolume(stream)
        Log.i(TAG, "Playback stream=$stream volume=$current")
        if (current == 0) {
            val target = (audioManager.getStreamMaxVolume(stream) * 0.6f).toInt().coerceAtLeast(1)
            runCatching { audioManager.setStreamVolume(stream, target, 0) }
                .onFailure { Log.w(TAG, "Could not raise $label volume", it) }
            current = audioManager.getStreamVolume(stream)
            Log.w(TAG, "$label volume was 0; now $current")
        }
        @Suppress("DEPRECATION")
        if (audioManager.isStreamMute(stream)) {
            audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
            current = audioManager.getStreamVolume(stream)
        }
        return if (current == 0) {
            "Turn up the $label volume to hear the translation."
        } else {
            null
        }
    }

    companion object {
        private const val TAG = "LiveTranslator"
        const val GOOGLE_TTS = "com.google.android.tts"
        const val SAMSUNG_TTS = "com.samsung.SMT"
    }
}
