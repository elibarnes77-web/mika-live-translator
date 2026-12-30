package com.livetranslator.app.speech

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.models.ModelStore
import java.io.File

data class WhisperHeard(
    val text: String,
    val languageCode: String?,
)

class WhisperEngine(private val store: ModelStore) : AutoCloseable {
    private var recognizer: OfflineRecognizer? = null

    @Synchronized
    fun prepare() {
        if (recognizer != null) return
        val dir = store.whisperDir()
        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = File(dir, "base-encoder.int8.onnx").absolutePath,
                    decoder = File(dir, "base-decoder.int8.onnx").absolutePath,
                    language = "",
                    task = "transcribe",
                ),
                tokens = File(dir, "base-tokens.txt").absolutePath,
                numThreads = 4,
                modelType = "whisper",
            ),
        )
        recognizer = OfflineRecognizer(config = config)
    }

    @Synchronized
    fun transcribe(pcm: ShortArray, sampleRate: Int = 16000): WhisperHeard {
        prepare()
        val engine = recognizer ?: return WhisperHeard("", null)
        if (pcm.isEmpty()) return WhisperHeard("", null)
        val samples = FloatArray(pcm.size) { pcm[it] / 32768f }
        val stream = engine.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            engine.decode(stream)
            val result = engine.getResult(stream)
            WhisperHeard(
                text = result.text.trim(),
                languageCode = Languages.normalize(result.lang),
            )
        } finally {
            stream.release()
        }
    }

    @Synchronized
    override fun close() {
        recognizer?.release()
        recognizer = null
    }
}
