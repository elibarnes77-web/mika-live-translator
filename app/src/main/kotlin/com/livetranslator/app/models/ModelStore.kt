package com.livetranslator.app.models

import android.content.Context
import java.io.File

class ModelStore(context: Context) {
    private val app = context.applicationContext
    val root: File = File(app.noBackupFilesDir, "models-v2")

    fun ready(): Boolean = MARKER.let { File(root, it).isFile } && required().all { File(root, it).isFile }

    fun whisperDir(): File = File(root, "whisper")
    fun m2mDir(): File = File(root, "mt/m2m")
    fun opusDir(name: String): File = File(root, "mt/$name")

    fun install(onProgress: (String, Float) -> Unit) {
        if (ready()) {
            onProgress("Ready", 1f)
            return
        }
        root.mkdirs()
        val files = assetFiles()
        val sizes = files.map { relative -> assetSize(relative) }
        val total = sizes.sum().coerceAtLeast(1L)
        var copied = 0L
        files.forEachIndexed { index, relative ->
            onProgress("Preparing offline models", copied.toFloat() / total.toFloat())
            copyAsset(relative, File(root, relative))
            copied += sizes[index]
        }
        File(root, MARKER).writeText("2.0.0\n")
        onProgress("Ready", 1f)
    }

    private fun required(): List<String> = assetFiles()

    private fun assetFiles(): List<String> = WHISPER + M2M + OPUS.flatMap { pair ->
        listOf(
            "mt/$pair/model.bin",
            "mt/$pair/config.json",
            "mt/$pair/shared_vocabulary.json",
            "mt/$pair/source.spm",
            "mt/$pair/target.spm",
        )
    }

    private fun assetSize(relative: String): Long =
        runCatching { app.assets.openFd(relative).use { it.length } }.getOrDefault(1L)

    private fun copyAsset(relative: String, destination: File) {
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        app.assets.open(relative).use { input ->
            partial.outputStream().use { output -> input.copyTo(output) }
        }
        if (destination.exists()) destination.delete()
        if (!partial.renameTo(destination)) {
            partial.copyTo(destination, overwrite = true)
            partial.delete()
        }
    }

    companion object {
        private const val MARKER = "ready.txt"
        val WHISPER = listOf(
            "whisper/base-encoder.int8.onnx",
            "whisper/base-decoder.int8.onnx",
            "whisper/base-tokens.txt",
        )
        val M2M = listOf(
            "mt/m2m/model.bin",
            "mt/m2m/config.json",
            "mt/m2m/shared_vocabulary.json",
            "mt/m2m/sentencepiece.bpe.model",
        )
        val OPUS = listOf(
            "opus-mt-en-ln",
            "opus-mt-ln-en",
            "opus-mt-en-kg",
            "opus-mt-kg-en",
            "opus-mt-en-lua",
            "opus-mt-lua-en",
        )
    }
}
