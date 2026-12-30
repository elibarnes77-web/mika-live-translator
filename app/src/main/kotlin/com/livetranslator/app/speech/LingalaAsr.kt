package com.livetranslator.app.speech

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import com.livetranslator.app.offline.LingalaPack
import com.livetranslator.app.offline.OnnxRuntimeLoader
import java.nio.FloatBuffer
import java.nio.LongBuffer

class LingalaAsr(private val pack: LingalaPack) : AutoCloseable {
    private var session: OrtSession? = null
    private var vocab: List<String> = emptyList()

    fun ready(): Boolean = pack.hearReady()

    fun recognize(pcm: ShortArray): String {
        if (!ready() || pcm.size < 1600) return ""
        val env = OnnxRuntimeLoader.environment()
        val model = session ?: env.createSession(pack.file("asr/model.onnx").absolutePath).also {
            session = it
            vocab = pack.file("asr/vocab.txt").readLines().map { line -> line.substringBeforeLast(' ') }
        }
        val samples = FloatArray(pcm.size) { index -> pcm[index] / 32768f }
        val feeds = mapOf(
            "input_values" to OnnxTensor.createTensor(env, FloatBuffer.wrap(samples), longArrayOf(1, samples.size.toLong())),
            "input_lengths" to OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(samples.size.toLong())), longArrayOf(1)),
        )
        val text = model.run(feeds).use { result ->
            decode(result[0].value)
        }
        feeds.values.forEach { it.close() }
        return text
    }

    private fun decode(value: Any?): String {
        val frames = when (value) {
            is Array<*> -> value[0] as Array<*>
            else -> return ""
        }
        val ids = mutableListOf<Int>()
        var previous = -1
        frames.forEach { frame ->
            val logits = frame as FloatArray
            var best = 0
            var score = logits[0]
            for (i in 1 until logits.size) {
                if (logits[i] > score) {
                    score = logits[i]
                    best = i
                }
            }
            if (best != previous && best != BLANK && best != UNK && best != BOS && best != EOS) {
                ids += best
            }
            previous = best
        }
        return ids.joinToString("") { id ->
            val piece = vocab.getOrElse(id) { "" }
            if (piece == "▁") " " else piece.replace("▁", " ")
        }.replace(Regex("\\s+"), " ").trim()
    }

    override fun close() {
        session?.close()
        session = null
    }

    companion object {
        private const val UNK = 27
        private const val BLANK = 28
        private const val BOS = 29
        private const val EOS = 30
    }
}
