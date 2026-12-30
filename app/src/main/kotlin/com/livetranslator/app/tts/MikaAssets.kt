package com.livetranslator.app.tts

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/** Copies the bundled Mika voice onto private storage so the native phonemizer can open it. */
object MikaAssets {
    const val MODEL_BYTES = 92_361_271L
    private const val STAMP = "bundle-1.5"

    fun install(context: Context): File {
        val root = File(context.applicationContext.filesDir, "mika-voice")
        val stamp = File(root, STAMP)
        val model = File(root, "kokoro-v1.0.int8.onnx")
        if (stamp.isFile && model.length() == MODEL_BYTES && File(root, "jasmine.bin").isFile &&
            File(root, "espeak-ng-data/phontab").isFile
        ) {
            return root
        }
        root.mkdirs()
        copyAsset(context, "kokoro-v1.0.int8.onnx", model)
        copyAsset(context, "jasmine.bin", File(root, "jasmine.bin"))
        copyAsset(context, "kanji_readings.tsv", File(root, "kanji_readings.tsv"))
        copyAsset(context, "mandarin_phonemes.tsv", File(root, "mandarin_phonemes.tsv"))
        copyTree(context, "espeak-ng-data", File(root, "espeak-ng-data"))
        check(model.length() == MODEL_BYTES) { "Bundled Mika model is incomplete." }
        stamp.writeText(STAMP)
        return root
    }

    private fun copyTree(context: Context, assetPath: String, dest: File) {
        val children = context.assets.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {
            copyAsset(context, assetPath, dest)
            return
        }
        dest.mkdirs()
        for (child in children) {
            copyTree(context, "$assetPath/$child", File(dest, child))
        }
    }

    private fun copyAsset(context: Context, assetPath: String, dest: File) {
        dest.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            FileOutputStream(dest).use { output -> input.copyTo(output) }
        }
    }
}
