package com.livetranslator.app.tts

import com.livetranslator.app.domain.Languages

/**
 * Mika is the only voice. English uses the packaged phonemizer.
 * Other languages use espeak phonemes and the same Jasmine style.
 * Lingala and Galician have no espeak voice, so synthesis fails and the phone voice may speak.
 */
object MikaLanguages {
    fun supports(languageCode: String): Boolean {
        val code = Languages.normalize(languageCode)
        return code != "ln" && code != "gl"
    }

    fun note(ready: Boolean): String = when {
        !ready -> "Mika's voice is starting."
        else -> "Mika speaks every language. The phone voice is used only if her voice cannot start."
    }
}
