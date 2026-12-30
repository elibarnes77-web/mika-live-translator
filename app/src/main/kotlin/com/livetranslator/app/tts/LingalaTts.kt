package com.livetranslator.app.tts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.livetranslator.app.offline.LingalaPack
import com.livetranslator.app.offline.OnnxRuntimeLoader
import java.nio.LongBuffer

class LingalaTts(private val pack: LingalaPack) {
    private var session: OrtSession? = null
    @Volatile private var track: AudioTrack? = null
    @Volatile var isPlaying: Boolean = false
        private set

    fun ready(): Boolean = pack.speakReady()

    fun speak(text: String, attributes: AudioAttributes) {
        if (!ready()) error("Download the Lingala voice on Wi-Fi first.")
        val env = OnnxRuntimeLoader.environment()
        val model = session ?: env.createSession(pack.file("tts/model.int8.onnx").absolutePath).also { session = it }
        val ids = tokenize(text)
        if (ids.isEmpty()) return
        val mask = LongArray(ids.size) { 1L }
        val feeds = mapOf(
            "input_ids" to OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())),
            "attention_mask" to OnnxTensor.createTensor(env, LongBuffer.wrap(mask), longArrayOf(1, mask.size.toLong())),
        )
        val wave = model.run(feeds).use { result -> flatten(result[0].value) }
        feeds.values.forEach { it.close() }
        play(wave, attributes)
    }

    fun stop() {
        isPlaying = false
        track?.pause()
        track?.flush()
        track?.release()
        track = null
    }

    private fun tokenize(text: String): LongArray {
        val chars = text.lowercase().mapNotNull { ch -> VOCAB[ch.toString()] }
        if (chars.isEmpty()) return LongArray(0)
        // MMS VITS expects a blank token (id 0) before, between, and after characters.
        val ids = LongArray(chars.size * 2 + 1)
        chars.forEachIndexed { index, id -> ids[index * 2 + 1] = id.toLong() }
        return ids
    }

    private fun flatten(value: Any?): FloatArray = when (value) {
        is Array<*> -> value[0] as FloatArray
        is FloatArray -> value
        else -> FloatArray(0)
    }

    private fun play(wave: FloatArray, attributes: AudioAttributes) {
        if (wave.isEmpty()) return
        val pcm = ShortArray(wave.size) { index ->
            (wave[index].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }
        val min = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val player = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(min, pcm.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track = player
        isPlaying = true
        player.write(pcm, 0, pcm.size)
        player.play()
        val durationMs = (pcm.size * 1000L) / SAMPLE_RATE
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < durationMs + 80 && track === player) {
            Thread.sleep(20)
        }
        if (track === player) {
            player.stop()
            player.release()
            track = null
            isPlaying = false
        }
    }

    companion object {
        private const val SAMPLE_RATE = 16000
        private val VOCAB = mapOf(
            "2" to 0, "m" to 1, "d" to 2, "r" to 3, "j" to 4, "l" to 5, "s" to 6, "8" to 7,
            "c" to 8, "-" to 9, "k" to 10, "e" to 11, "p" to 12, "0" to 13, "g" to 14, "u" to 15,
            "w" to 16, "7" to 17, "4" to 18, "b" to 19, "f" to 20, "v" to 21, "i" to 22, "1" to 23,
            "3" to 24, "o" to 25, "t" to 26, "6" to 27, "z" to 28, "a" to 29, "y" to 30, "5" to 31,
            "n" to 32, "q" to 33, " " to 34, "ʼ" to 35, "'" to 36, "h" to 37, "_" to 38,
        )
    }
}
