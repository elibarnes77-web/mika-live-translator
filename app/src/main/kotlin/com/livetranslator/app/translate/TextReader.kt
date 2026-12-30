package com.livetranslator.app.translate

import android.graphics.Bitmap

class TextReader {
    suspend fun read(bitmap: Bitmap): String {
        error("Photo reading is not included. Type the text instead. Translation itself stays on this phone.")
    }

    fun close() = Unit
}
