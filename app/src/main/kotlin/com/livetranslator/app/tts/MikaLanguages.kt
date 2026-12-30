package com.livetranslator.app.tts

import com.livetranslator.app.domain.Languages

/**
 * Pocket Dungeons ships English pronunciation data, and the phonemizer entry point
 * converts a phrase with no language argument. Mika can speak English. Other languages
 * use the phone voice.
 */
object MikaLanguages {
    fun supports(languageCode: String): Boolean = Languages.normalize(languageCode) == "en"

    fun note(choiceUsesMika: Boolean, imported: Boolean): String = when {
        !choiceUsesMika -> "Using the phone voice."
        !imported -> "Mika's voice is not ready. Using the phone voice."
        else -> "Mika speaks English. Other languages use the phone voice."
    }
}
