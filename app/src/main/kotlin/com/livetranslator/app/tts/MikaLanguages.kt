package com.livetranslator.app.tts

import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.Voices

/**
 * Maps Live Translator language tags onto the speech kit codes.
 * zh-HK and zh-MO become Cantonese.
 */
object MikaLanguages {
    fun kitCode(languageTag: String): String? {
        val normalized = Languages.normalize(languageTag) ?: return null
        if (Languages.known(normalized) == null) return null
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

    fun note(ready: Boolean, voiceId: String = Voices.jasmine.id): String {
        val voice = Voices.known(voiceId)
        return when {
            !ready -> "${voice.label} is starting."
            else -> "${voice.label} is speaking. Cantonese, Lingala, Kikongo, and Tshiluba are experimental, so the text stays on screen."
        }
    }

    const val UNAVAILABLE = "voice unavailable for this language"
}
