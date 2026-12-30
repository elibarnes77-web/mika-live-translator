package com.livetranslator.app.domain

data class BuiltInLanguage(
    val language: AppLanguage,
    val note: String,
)

object OfflineCatalog {
    val languages: List<BuiltInLanguage> = Languages.all.map { language ->
        BuiltInLanguage(language, noteFor(language.code))
    }

    fun noteFor(code: String): String = when (Languages.normalize(code)) {
        "yue" -> "Built in. Speech recognition can hear Cantonese. Translation goes through Mandarin, then a Cantonese wording step. Mika speaks Cantonese. This path is experimental."
        "ln" -> "Built in. Lingala translation uses the Lingala model through English. Mika speaks Lingala. Experimental."
        "kg" -> "Built in. Kikongo translation uses the Kikongo model through English. Whisper does not name Kikongo, so speaking Kikongo may be heard as another language. Mika speaks Kikongo. Experimental."
        "lua" -> "Built in. Tshiluba translation uses the Tshiluba model through English. Whisper does not name Tshiluba, so speaking Tshiluba may be heard as another language. Mika speaks Tshiluba. Experimental."
        else -> "Built in. Hearing, translation, and Mika's voice all run on this phone."
    }
}
