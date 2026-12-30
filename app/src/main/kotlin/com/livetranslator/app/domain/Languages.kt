package com.livetranslator.app.domain

data class AppLanguage(
    val code: String,
    val speechTag: String,
    val englishName: String,
    val nativeName: String,
)

object Languages {
    val english = AppLanguage("en", "en-US", "English", "English")
    val spanish = AppLanguage("es", "es-US", "Spanish", "Español")

    val all: List<AppLanguage> = listOf(
        english,
        spanish,
        AppLanguage("fr", "fr-FR", "French", "Français"),
        AppLanguage("de", "de-DE", "German", "Deutsch"),
        AppLanguage("it", "it-IT", "Italian", "Italiano"),
        AppLanguage("pt", "pt-BR", "Portuguese", "Português"),
        AppLanguage("zh", "zh-CN", "Chinese", "中文"),
        AppLanguage("ja", "ja-JP", "Japanese", "日本語"),
        AppLanguage("ko", "ko-KR", "Korean", "한국어"),
        AppLanguage("ar", "ar-SA", "Arabic", "العربية"),
        AppLanguage("hi", "hi-IN", "Hindi", "हिन्दी"),
        AppLanguage("ru", "ru-RU", "Russian", "Русский"),
        AppLanguage("nl", "nl-NL", "Dutch", "Nederlands"),
        AppLanguage("pl", "pl-PL", "Polish", "Polski"),
        AppLanguage("tr", "tr-TR", "Turkish", "Türkçe"),
        AppLanguage("vi", "vi-VN", "Vietnamese", "Tiếng Việt"),
        AppLanguage("th", "th-TH", "Thai", "ไทย"),
        AppLanguage("id", "id-ID", "Indonesian", "Indonesia"),
        AppLanguage("uk", "uk-UA", "Ukrainian", "Українська"),
        AppLanguage("sv", "sv-SE", "Swedish", "Svenska"),
    )

    fun byCode(code: String): AppLanguage =
        all.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: english

    fun normalize(code: String?): String? {
        if (code.isNullOrBlank() || code == "und") return null
        return code.substringBefore('-').substringBefore('_').lowercase()
    }
}

data class LanguagePair(
    val mine: AppLanguage,
    val theirs: AppLanguage,
) {
    fun swapped(): LanguagePair = LanguagePair(theirs, mine)

    fun other(code: String): AppLanguage =
        if (Languages.normalize(code) == mine.code) theirs else mine
}
