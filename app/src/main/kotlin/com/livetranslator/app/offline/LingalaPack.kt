package com.livetranslator.app.offline

import android.content.Context
import java.io.File

data class PackFile(
    val relativePath: String,
    val url: String,
    val minBytes: Long,
)

class LingalaPack(context: Context) {
    private val root = File(context.applicationContext.filesDir, "lingala-pack")

    fun directory(): File = root

    fun translationReady(): Boolean = TRANSLATION_FILES.all { present(it) }

    fun hearReady(): Boolean = ASR_FILES.all { present(it) }

    fun speakReady(): Boolean = TTS_FILES.all { present(it) }

    fun ready(): Boolean = translationReady() && hearReady() && speakReady()

    fun file(relativePath: String): File = File(root, relativePath)

    fun download(onStatus: (String) -> Unit) {
        root.mkdirs()
        val files = TRANSLATION_FILES + ASR_FILES + TTS_FILES
        files.forEachIndexed { index, item ->
            if (present(item)) return@forEachIndexed
            val label = item.relativePath.substringAfterLast('/')
            onStatus("Downloading Lingala ${index + 1} of ${files.size}: $label")
            FileDownloader.download(item.url, file(item.relativePath)) { copied, total ->
                if (total > 0) {
                    val percent = ((copied * 100) / total).toInt().coerceIn(0, 100)
                    onStatus("Downloading $label · $percent%")
                }
            }
            if (!present(item)) error("Lingala file ${item.relativePath} did not finish downloading.")
        }
        if (!ready()) error("The Lingala pack is incomplete.")
    }

    private fun present(item: PackFile): Boolean = file(item.relativePath).length() >= item.minBytes

    companion object {
        private const val SASHA = "https://huggingface.co/SashaSobchuk/opus-mt-onnx-int8/resolve/main"
        private const val YELLOW = "https://huggingface.co/olaverse/YellowMIST-Translate-OPUS-MT/resolve/main"
        private const val ASR = "https://huggingface.co/OpenVoiceOS/misterkissi-w2v2-lg-xls-r-300m-lingala-onnx/resolve/main"

        val TRANSLATION_FILES = listOf(
            PackFile("translate/en-ln/encoder_model_quantized.onnx", "$SASHA/opus-mt-en-ln/encoder_model_quantized.onnx", 40_000_000),
            PackFile("translate/en-ln/decoder_model_merged_quantized.onnx", "$SASHA/opus-mt-en-ln/decoder_model_merged_quantized.onnx", 70_000_000),
            PackFile("translate/en-ln/tokenizer.json", "$SASHA/opus-mt-en-ln/tokenizer.json", 1_000_000),
            PackFile("translate/en-ln/config.json", "$SASHA/opus-mt-en-ln/config.json", 500),
            PackFile("translate/en-ln/source.spm", "https://huggingface.co/Helsinki-NLP/opus-mt-en-ln/resolve/main/source.spm", 100_000),
            PackFile("translate/fr-ln/encoder_model_quantized.onnx", "$SASHA/opus-mt-fr-ln/encoder_model_quantized.onnx", 40_000_000),
            PackFile("translate/fr-ln/decoder_model_merged_quantized.onnx", "$SASHA/opus-mt-fr-ln/decoder_model_merged_quantized.onnx", 70_000_000),
            PackFile("translate/fr-ln/tokenizer.json", "$SASHA/opus-mt-fr-ln/tokenizer.json", 1_000_000),
            PackFile("translate/fr-ln/config.json", "$SASHA/opus-mt-fr-ln/config.json", 500),
            PackFile("translate/fr-ln/source.spm", "https://huggingface.co/Helsinki-NLP/opus-mt-fr-ln/resolve/main/source.spm", 100_000),
            PackFile("translate/ln-en/encoder.int8.onnx", "$YELLOW/lin_Latn-eng_Latn/standard-opus-mt-ln-en/encoder.int8.onnx", 40_000_000),
            PackFile("translate/ln-en/decoder.int8.onnx", "$YELLOW/lin_Latn-eng_Latn/standard-opus-mt-ln-en/decoder.int8.onnx", 70_000_000),
            PackFile("translate/ln-en/spm.json", "$YELLOW/lin_Latn-eng_Latn/standard-opus-mt-ln-en/spm.json", 1_000_000),
            PackFile("translate/ln-en/translate.json", "$YELLOW/lin_Latn-eng_Latn/standard-opus-mt-ln-en/translate.json", 200),
            PackFile("translate/ln-en/source.spm", "https://huggingface.co/Helsinki-NLP/opus-mt-ln-en/resolve/main/source.spm", 100_000),
        )

        val ASR_FILES = listOf(
            PackFile("asr/model.onnx", "$ASR/model.onnx", 1_000_000),
            PackFile("asr/model.onnx.data", "$ASR/model.onnx.data", 1_000_000_000),
            PackFile("asr/vocab.txt", "$ASR/vocab.txt", 80),
        )

        val TTS_FILES = listOf(
            PackFile(
                "tts/model.int8.onnx",
                "https://filebin.net/livetranslator13voice/mms-tts-lin.int8.onnx",
                38_000_000,
            ),
        )
    }
}
