package com.livetranslator.app.translate

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.LongBuffer

class MarianTranslator(
    private val env: OrtEnvironment,
    directory: File,
    private val format: Format,
) : AutoCloseable {
    enum class Format { OPTIMUM, YELLOWMIST }

    private val encoder: OrtSession
    private val decoder: OrtSession
    private val sourceTokenizer: UnigramTokenizer
    private val targetTokenizer: UnigramTokenizer
    private val idTokenizer: UnigramTokenizer

    init {
        when (format) {
            Format.OPTIMUM -> {
                encoder = env.createSession(File(directory, "encoder_model_quantized.onnx").absolutePath)
                decoder = env.createSession(File(directory, "decoder_model_merged_quantized.onnx").absolutePath)
                val tokenizer = UnigramTokenizer.fromTokenizerJson(File(directory, "tokenizer.json"))
                val sentencePiece = File(directory, "source.spm")
                sourceTokenizer = if (sentencePiece.exists()) UnigramTokenizer.fromSentencePiece(sentencePiece) else tokenizer
                targetTokenizer = tokenizer
                idTokenizer = tokenizer
            }
            Format.YELLOWMIST -> {
                encoder = env.createSession(File(directory, "encoder.int8.onnx").absolutePath)
                decoder = env.createSession(File(directory, "decoder.int8.onnx").absolutePath)
                sourceTokenizer = UnigramTokenizer.fromSentencePiece(File(directory, "source.spm"))
                targetTokenizer = UnigramTokenizer.fromSpmJson(File(directory, "spm.json"))
                idTokenizer = targetTokenizer
            }
        }
    }

    fun translate(text: String): String {
        val encoded = sourceTokenizer.encode(text)
        val ids = if (sourceTokenizer !== targetTokenizer) sourceTokenizer.remap(encoded, targetTokenizer) else encoded
        if (ids.size <= 1) return ""
        return if (format == Format.OPTIMUM) translateOptimum(ids) else translateYellowmist(ids)
    }

    private fun translateOptimum(ids: LongArray): String {
        val mask = LongArray(ids.size) { 1L }
        val hidden = runEncoder(ids, mask, "last_hidden_state")
        val layers = 6
        val past = mutableMapOf<String, OnnxTensor>()
        for (layer in 0 until layers) {
            past["past_key_values.$layer.decoder.key"] = emptyCache()
            past["past_key_values.$layer.decoder.value"] = emptyCache()
            past["past_key_values.$layer.encoder.key"] = emptyCache()
            past["past_key_values.$layer.encoder.value"] = emptyCache()
        }
        val outputIds = mutableListOf<Int>()
        var next = START
        var useCache = false
        try {
            repeat(MAX_TOKENS) {
                val feeds = mutableMapOf<String, OnnxTensor>(
                    "input_ids" to longTensor(longArrayOf(next.toLong()), longArrayOf(1, 1)),
                    "encoder_attention_mask" to longTensor(mask, longArrayOf(1, mask.size.toLong())),
                    "encoder_hidden_states" to hidden,
                    "use_cache_branch" to boolTensor(useCache),
                )
                feeds.putAll(past)
                decoder.run(feeds).use { result ->
                    val logits = logitsOf(result[0].value)
                    logits[PAD] = -1e9f
                    val chosen = argmax(logits)
                    feeds.filterKeys { it !in past && it != "encoder_hidden_states" }.values.forEach { it.close() }
                    if (chosen == EOS) return decode(outputIds)
                    outputIds += chosen
                    next = chosen
                    val present = result.drop(1)
                    val names = decoder.outputNames.toList().drop(1)
                    val updated = mutableMapOf<String, OnnxTensor>()
                    names.forEachIndexed { index, name ->
                        val pastName = name.replace("present", "past_key_values")
                        val tensor = present[index] as OnnxTensor
                        if (!useCache || pastName.contains(".decoder.")) {
                            updated[pastName] = copyTensor(tensor)
                        }
                    }
                    past.filterKeys { key -> key.contains(".decoder.") || !useCache }.values.forEach { it.close() }
                    past.putAll(updated)
                    useCache = true
                }
            }
        } finally {
            past.values.forEach { it.close() }
            hidden.close()
        }
        return decode(outputIds)
    }

    private fun translateYellowmist(ids: LongArray): String {
        val mask = LongArray(ids.size) { 1L }
        val encoderOut = encoder.run(
            mapOf(
                "input_ids" to longTensor(ids, longArrayOf(1, ids.size.toLong())),
                "attention_mask" to longTensor(mask, longArrayOf(1, mask.size.toLong())),
            ),
        )
        val cross = mutableMapOf<String, OnnxTensor>()
        encoder.outputNames.forEachIndexed { index, name ->
            cross[name] = copyTensor(encoderOut[index] as OnnxTensor)
        }
        encoderOut.close()
        val past = mutableMapOf<String, OnnxTensor>()
        for (layer in 0 until 6) {
            past["past_k$layer"] = emptyCache()
            past["past_v$layer"] = emptyCache()
        }
        val outputIds = mutableListOf<Int>()
        var next = START
        try {
            for (position in 0 until MAX_TOKENS) {
                val feeds = mutableMapOf<String, OnnxTensor>(
                    "input_ids" to longTensor(longArrayOf(next.toLong()), longArrayOf(1, 1)),
                    "position" to longTensor(longArrayOf(position.toLong()), longArrayOf(1)),
                    "encoder_attention_mask" to longTensor(mask, longArrayOf(1, mask.size.toLong())),
                )
                feeds.putAll(past)
                feeds.putAll(cross)
                decoder.run(feeds).use { result ->
                    val logits = logitsOf(result[0].value)
                    logits[PAD] = -1e9f
                    val chosen = argmax(logits)
                    feeds["input_ids"]?.close()
                    feeds["position"]?.close()
                    feeds["encoder_attention_mask"]?.close()
                    if (chosen == EOS) return decode(outputIds)
                    outputIds += chosen
                    next = chosen
                    past.values.forEach { it.close() }
                    past.clear()
                    decoder.outputNames.drop(1).forEachIndexed { index, name ->
                        val pastName = name.replace("present", "past")
                        past[pastName] = copyTensor(result[index + 1] as OnnxTensor)
                    }
                }
            }
        } finally {
            past.values.forEach { it.close() }
            cross.values.forEach { it.close() }
        }
        return decode(outputIds)
    }

    private fun runEncoder(ids: LongArray, mask: LongArray, output: String): OnnxTensor {
        encoder.run(
            mapOf(
                "input_ids" to longTensor(ids, longArrayOf(1, ids.size.toLong())),
                "attention_mask" to longTensor(mask, longArrayOf(1, mask.size.toLong())),
            ),
        ).use { result ->
            val index = encoder.outputNames.indexOf(output).coerceAtLeast(0)
            return copyTensor(result[index] as OnnxTensor)
        }
    }

    private fun decode(ids: List<Int>): String = idTokenizer.decode(ids)

    private fun emptyCache(): OnnxTensor =
        OnnxTensor.createTensor(env, java.nio.FloatBuffer.allocate(0), longArrayOf(1, 8, 0, 64))

    private fun longTensor(values: LongArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(env, LongBuffer.wrap(values), shape)

    private fun boolTensor(value: Boolean): OnnxTensor =
        OnnxTensor.createTensor(env, booleanArrayOf(value))

    private fun copyTensor(tensor: OnnxTensor): OnnxTensor {
        val info = tensor.info
        val buffer = tensor.floatBuffer
        val copy = FloatArray(buffer.remaining())
        buffer.get(copy)
        return OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(copy), info.shape)
    }

    private fun logitsOf(value: Any?): FloatArray {
        return when (value) {
            is Array<*> -> {
                val first = value[0]
                when (first) {
                    is FloatArray -> first
                    is Array<*> -> first[0] as FloatArray
                    else -> error("Unexpected translation output.")
                }
            }
            else -> error("Unexpected translation output.")
        }
    }

    private fun argmax(values: FloatArray): Int {
        var best = 0
        var score = values[0]
        for (i in 1 until values.size) {
            if (values[i] > score) {
                score = values[i]
                best = i
            }
        }
        return best
    }

    override fun close() {
        encoder.close()
        decoder.close()
    }

    companion object {
        private const val EOS = 0
        private const val PAD = 58313
        private const val START = 58313
        private const val MAX_TOKENS = 96
    }
}
