package com.livetranslator.app.translate

class NativeMt private constructor(private var handle: Long) : AutoCloseable {
    fun translate(text: String, sourcePrefix: String, targetPrefix: String, addEos: Boolean): String {
        check(handle != 0L) { "Translator is closed." }
        return translate(handle, text, sourcePrefix, targetPrefix, addEos).trim()
    }

    override fun close() {
        if (handle != 0L) {
            close(handle)
            handle = 0L
        }
    }

    companion object {
        init {
            System.loadLibrary("ctranslate2")
            System.loadLibrary("ltmt")
        }

        fun load(modelDir: String, sourceSpm: String, targetSpm: String, computeType: String): NativeMt {
            val handle = open(modelDir, sourceSpm, targetSpm, computeType)
            check(handle != 0L) { "Could not open the translator." }
            return NativeMt(handle)
        }

        @JvmStatic private external fun open(
            modelDir: String,
            sourceSpm: String,
            targetSpm: String,
            computeType: String,
        ): Long

        @JvmStatic private external fun translate(
            handle: Long,
            text: String,
            sourcePrefix: String,
            targetPrefix: String,
            addEos: Boolean,
        ): String

        @JvmStatic private external fun close(handle: Long)
    }
}
