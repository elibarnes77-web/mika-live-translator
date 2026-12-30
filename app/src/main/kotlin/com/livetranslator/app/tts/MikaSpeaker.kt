package com.livetranslator.app.tts

import android.content.Context
import com.livetranslator.app.data.PreferencesStore
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import io.lumavoice.soft.LocalSynth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

class MikaSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = PreferencesStore(appContext)
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val generation = AtomicLong(0)
    private val lock = Any()
    private var synth: LocalSynth? = null
    @Volatile private var track: AudioTrack? = null
    @Volatile var isPlaying: Boolean = false
        private set
    @Volatile var ready: Boolean = false
        private set
    var lastError: String? = null
        private set

    fun prepare(): Boolean {
        return try {
            synchronized(lock) {
                if (synth == null) synth = LocalSynth(appContext)
            }
            synth?.warmUp()
            ready = true
            lastError = null
            true
        } catch (error: Throwable) {
            ready = false
            lastError = error.message ?: "Mika's voice could not start."
            false
        }
    }

    suspend fun speak(
        text: String,
        languageTag: String,
        attributes: AudioAttributes,
        voiceCallVolume: Boolean,
    ): SpeakResult = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext SpeakResult(false, "mika", "Nothing to speak.")
        val kitCode = MikaLanguages.kitCode(languageTag)
            ?: return@withContext SpeakResult(false, "mika", MikaLanguages.UNAVAILABLE)
        if (!ready && !prepare()) {
            return@withContext SpeakResult(false, "mika", lastError ?: MikaLanguages.UNAVAILABLE)
        }
        val volumeMessage = ensureAudibleVolume(voiceCallVolume)
        if (volumeMessage != null) return@withContext SpeakResult(false, "mika", volumeMessage)
        val token = generation.incrementAndGet()
        var audio: AudioTrack? = null
        try {
            val engine = synchronized(lock) { synth } ?: return@withContext SpeakResult(false, "mika", "Mika's voice is not ready.")
            val opened = openOutput(attributes)
            audio = opened
            synchronized(lock) {
                if (token != generation.get()) return@withContext SpeakResult(true, "mika")
                track = opened
                opened.play()
            }
            isPlaying = true
            var writtenBytes = 0
            engine.generate(text, kitCode, prefs.loadVoice(), object : LocalSynth.Sink {
                override fun active(): Boolean = token == generation.get()
                override fun write(pcm: ByteArray): Boolean {
                    if (!active()) return false
                    var offset = 0
                    while (offset < pcm.size && active()) {
                        val written = opened.write(pcm, offset, pcm.size - offset)
                        if (written < 0) return false
                        if (written == 0) {
                            Thread.sleep(8)
                            continue
                        }
                        offset += written
                        writtenBytes += written
                    }
                    return active()
                }
            })
            if (token == generation.get()) {
                waitForDrain(opened, token, writtenBytes)
            }
            SpeakResult(token == generation.get() || !isPlaying, "mika")
        } catch (error: Throwable) {
            if (token != generation.get()) SpeakResult(true, "mika")
            else SpeakResult(false, "mika", MikaLanguages.UNAVAILABLE)
        } finally {
            isPlaying = false
            synchronized(lock) {
                if (track === audio) track = null
            }
            audio?.let {
                runCatching { it.pause() }
                runCatching { it.flush() }
                runCatching { it.release() }
            }
        }
    }

    fun reloadImported() {
        synchronized(lock) {
            runCatching { synth?.reloadImported() }
        }
    }

    suspend fun previewImported(
        table: java.io.File,
        speed: Float,
        pitch: Double,
        pauseMs: Int,
        attributes: AudioAttributes,
    ): SpeakResult = withContext(Dispatchers.IO) {
        if (!ready && !prepare()) {
            return@withContext SpeakResult(false, "mika", lastError ?: "The preview could not start.")
        }
        val token = generation.incrementAndGet()
        var audio: AudioTrack? = null
        try {
            val engine = synchronized(lock) { synth } ?: return@withContext SpeakResult(false, "mika", "The preview could not start.")
            val opened = openOutput(attributes)
            audio = opened
            synchronized(lock) {
                if (token != generation.get()) return@withContext SpeakResult(true, "mika")
                track = opened
                opened.play()
            }
            isPlaying = true
            var writtenBytes = 0
            engine.previewImported("This is a short preview.", "en", table, speed, pitch, pauseMs, object : LocalSynth.Sink {
                override fun active(): Boolean = token == generation.get()
                override fun write(pcm: ByteArray): Boolean {
                    if (!active()) return false
                    var offset = 0
                    while (offset < pcm.size && active()) {
                        val written = opened.write(pcm, offset, pcm.size - offset)
                        if (written < 0) return false
                        if (written == 0) {
                            Thread.sleep(8)
                            continue
                        }
                        offset += written
                        writtenBytes += written
                    }
                    return active()
                }
            })
            if (token == generation.get()) waitForDrain(opened, token, writtenBytes)
            SpeakResult(true, "mika")
        } catch (error: Throwable) {
            SpeakResult(false, "mika", "The preview could not play.")
        } finally {
            isPlaying = false
            synchronized(lock) {
                if (track === audio) track = null
            }
            audio?.let {
                runCatching { it.pause() }
                runCatching { it.flush() }
                runCatching { it.release() }
            }
        }
    }

    fun stop() {
        generation.incrementAndGet()
        isPlaying = false
        val current = track
        track = null
        current?.let {
            runCatching { it.pause() }
            runCatching { it.flush() }
        }
    }

    fun shutdown() {
        stop()
        synchronized(lock) {
            synth?.close()
            synth = null
        }
        ready = false
    }

    private fun openOutput(attributes: AudioAttributes): AudioTrack {
        val minimum = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minimum > 0)
        val bytes = maxOf(minimum, if (Build.VERSION.SDK_INT >= 31) RATE * 2 else RATE / 2)
        val created = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bytes)
            .build()
        check(created.state == AudioTrack.STATE_INITIALIZED)
        return created
    }

    private fun waitForDrain(audio: AudioTrack, token: Long, writtenBytes: Int) {
        val frames = writtenBytes / 2
        if (frames <= 0) return
        val start = System.currentTimeMillis()
        var lastHead = -1
        var lastMove = start
        while (token == generation.get() && System.currentTimeMillis() - start < 120_000) {
            val head = audio.playbackHeadPosition
            if (head >= frames) break
            if (head != lastHead) {
                lastHead = head
                lastMove = System.currentTimeMillis()
            } else if (head > 0 && System.currentTimeMillis() - lastMove > 800) {
                break
            } else if (head == 0 && System.currentTimeMillis() - start > 2_500) {
                break
            }
            Thread.sleep(20)
        }
    }

    private fun ensureAudibleVolume(voiceCallVolume: Boolean): String? {
        val stream = if (voiceCallVolume) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        val label = if (voiceCallVolume) "call" else "media"
        var current = audioManager.getStreamVolume(stream)
        if (current == 0) {
            val target = (audioManager.getStreamMaxVolume(stream) * 0.6f).toInt().coerceAtLeast(1)
            runCatching { audioManager.setStreamVolume(stream, target, 0) }
            current = audioManager.getStreamVolume(stream)
        }
        @Suppress("DEPRECATION")
        if (audioManager.isStreamMute(stream)) {
            audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
            current = audioManager.getStreamVolume(stream)
        }
        return if (current == 0) "Turn up the $label volume to hear the translation." else null
    }

    companion object {
        private const val RATE = 24_000
    }
}
