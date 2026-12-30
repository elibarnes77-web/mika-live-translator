package com.livetranslator.app.domain

data class BuiltInLanguage(
    val language: AppLanguage,
    val note: String,
    val support: SpeechSupport,
    val current: Boolean,
)

object OfflineCatalog {
    val languages: List<BuiltInLanguage> = Languages.all.map { language ->
        BuiltInLanguage(
            language = language,
            note = noteFor(language.code),
            support = Languages.speechSupport(language.code),
            current = Languages.current.any { it.code == language.code },
        )
    }

    fun noteFor(code: String): String {
        val support = Languages.speechSupport(code).label
        return when (Languages.normalize(code)) {
            "en" -> "$support. Hearing, translation, and speech all run on this phone."
            "yue" -> "$support. Speech recognition can hear Cantonese. Translation goes through Mandarin, then a Cantonese wording step. This path is experimental."
            "ln" -> "$support. Lingala translation uses the Lingala model through English. Experimental."
            "kg" -> "$support. Kikongo translation uses the Kikongo model through English. Whisper does not name Kikongo, so speaking Kikongo may be heard as another language. Experimental."
            "lua" -> "$support. Tshiluba translation uses the Tshiluba model through English. Whisper does not name Tshiluba, so speaking Tshiluba may be heard as another language. Experimental."
            else -> "$support. Hearing, translation, and speech all run on this phone. The voice is an English Kokoro voice, so this language is accented."
        }
    }
}
