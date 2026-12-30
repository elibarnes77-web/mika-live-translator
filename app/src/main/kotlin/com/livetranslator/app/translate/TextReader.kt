package com.livetranslator.app.translate

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

class TextReader {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun read(bitmap: Bitmap): String {
        val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text.trim()
        if (text.isEmpty()) error("No text was found in that photo.")
        return text
    }

    fun close() {
        recognizer.close()
    }
}
