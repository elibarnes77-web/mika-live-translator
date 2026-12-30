package com.livetranslator.app.tts

import com.livetranslator.app.domain.Languages

/**
 * Maps Live Translator language tags onto the Jasmine kit codes.
 * zh-HK and zh-MO become Cantonese. Other app languages have no kit voice.
 */
object MikaLanguages {
    private val kitCodes = setOf(
        "en", "es", "fr", "ja", "zh", "yue", "ru", "pt", "it", "de", "hi", "ko", "ar", "sw", "ln", "kg", "lua",
    )

    fun kitCode(languageTag: String): String? {
        val normalized = Languages.normalize(languageTag) ?: return null
        if (normalized !in kitCodes) return null
        val tag = languageTag.trim().replace('_', '-')
        return when (normalized) {
            "yue" -> "yue"
            "zh" -> if (tag.endsWith("-HK", true) || tag.endsWith("-MO", true)) "yue" else tag.ifBlank { "zh" }
            "es" -> tag.ifBlank { "es" }
            "pt" -> tag.ifBlank { "pt" }
            else -> normalized
        }
    }

    fun supports(languageTag: String): Boolean = kitCode(languageTag) != null

    fun experimental(languageTag: String): Boolean =
        Languages.normalize(languageTag) in setOf("yue", "ln", "kg", "lua")

    fun note(ready: Boolean): String = when {
        !ready -> "Mika's voice is starting."
        else -> "Mika is the only voice. Cantonese, Lingala, Kikongo, and Tshiluba are experimental, so the text stays on screen."
    }

    const val UNAVAILABLE = "voice unavailable for this language"
}
