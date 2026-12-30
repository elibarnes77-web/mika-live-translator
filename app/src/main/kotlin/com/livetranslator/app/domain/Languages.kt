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
        AppLanguage("zh", "zh-CN", "Mandarin Chinese", "中文"),
        AppLanguage("yue", "yue-HK", "Cantonese", "廣東話"),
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
        AppLanguage("af", "af-ZA", "Afrikaans", "Afrikaans"),
        AppLanguage("sq", "sq-AL", "Albanian", "Shqip"),
        AppLanguage("be", "be-BY", "Belarusian", "Беларуская"),
        AppLanguage("bn", "bn-IN", "Bengali", "বাংলা"),
        AppLanguage("bg", "bg-BG", "Bulgarian", "Български"),
        AppLanguage("ca", "ca-ES", "Catalan", "Català"),
        AppLanguage("hr", "hr-HR", "Croatian", "Hrvatski"),
        AppLanguage("cs", "cs-CZ", "Czech", "Čeština"),
        AppLanguage("da", "da-DK", "Danish", "Dansk"),
        AppLanguage("eo", "eo", "Esperanto", "Esperanto"),
        AppLanguage("et", "et-EE", "Estonian", "Eesti"),
        AppLanguage("fi", "fi-FI", "Finnish", "Suomi"),
        AppLanguage("gl", "gl-ES", "Galician", "Galego"),
        AppLanguage("ka", "ka-GE", "Georgian", "ქართული"),
        AppLanguage("el", "el-GR", "Greek", "Ελληνικά"),
        AppLanguage("gu", "gu-IN", "Gujarati", "ગુજરાતી"),
        AppLanguage("ht", "ht-HT", "Haitian Creole", "Kreyòl ayisyen"),
        AppLanguage("he", "he-IL", "Hebrew", "עברית"),
        AppLanguage("hu", "hu-HU", "Hungarian", "Magyar"),
        AppLanguage("is", "is-IS", "Icelandic", "Íslenska"),
        AppLanguage("ga", "ga-IE", "Irish", "Gaeilge"),
        AppLanguage("kn", "kn-IN", "Kannada", "ಕನ್ನಡ"),
        AppLanguage("lv", "lv-LV", "Latvian", "Latviešu"),
        AppLanguage("lt", "lt-LT", "Lithuanian", "Lietuvių"),
        AppLanguage("mk", "mk-MK", "Macedonian", "Македонски"),
        AppLanguage("ms", "ms-MY", "Malay", "Bahasa Melayu"),
        AppLanguage("mt", "mt-MT", "Maltese", "Malti"),
        AppLanguage("mr", "mr-IN", "Marathi", "मराठी"),
        AppLanguage("no", "nb-NO", "Norwegian", "Norsk"),
        AppLanguage("fa", "fa-IR", "Persian", "فارسی"),
        AppLanguage("ro", "ro-RO", "Romanian", "Română"),
        AppLanguage("sk", "sk-SK", "Slovak", "Slovenčina"),
        AppLanguage("sl", "sl-SI", "Slovenian", "Slovenščina"),
        AppLanguage("sw", "sw-KE", "Swahili", "Kiswahili"),
        AppLanguage("ln", "ln-CD", "Lingala", "Lingála"),
        AppLanguage("tl", "fil-PH", "Tagalog", "Tagalog"),
        AppLanguage("ta", "ta-IN", "Tamil", "தமிழ்"),
        AppLanguage("te", "te-IN", "Telugu", "తెలుగు"),
        AppLanguage("ur", "ur-PK", "Urdu", "اردو"),
        AppLanguage("cy", "cy-GB", "Welsh", "Cymraeg"),
    )

    fun byCode(code: String): AppLanguage =
        known(code) ?: english

    fun known(code: String?): AppLanguage? {
        val normalized = normalize(code) ?: return null
        return all.firstOrNull { it.code == normalized }
    }

    fun normalize(code: String?): String? {
        if (code.isNullOrBlank() || code.equals("und", ignoreCase = true)) return null
        val tag = code.trim().replace('_', '-')
        val primary = tag.substringBefore('-').lowercase()
        val region = tag.substringAfter('-', missingDelimiterValue = "").substringBefore('-').uppercase()
        return when {
            primary == "yue" -> "yue"
            primary == "zh" && region in setOf("HK", "MO") -> "yue"
            primary == "cmn" -> "zh"
            primary == "iw" -> "he"
            primary == "in" -> "id"
            primary == "fil" -> "tl"
            primary == "nb" || primary == "nn" -> "no"
            primary == "lin" -> "ln"
            else -> primary
        }
    }

    /** ML Kit has no Cantonese model. Written Cantonese uses the Chinese pack. */
    fun translateCode(code: String): String = if (normalize(code) == "yue") "zh" else (normalize(code) ?: code)

    fun usesLingalaPack(code: String): Boolean = normalize(code) == "ln"

    fun speechCandidates(language: AppLanguage): List<String> = when (language.code) {
        "yue" -> listOf("yue-HK", "zh-HK", "yue-Hant-HK", "zh-HK")
        "zh" -> listOf("zh-CN", "cmn-Hans-CN", "zh-TW")
        "ln" -> listOf("ln-CD", "ln-CG", "ln")
        "sw" -> listOf("sw-KE", "sw-TZ", "sw")
        "ar" -> listOf("ar-SA", "ar-EG", "ar")
        "pt" -> listOf("pt-BR", "pt-PT", "pt")
        "es" -> listOf("es-US", "es-ES", "es-MX", "es")
        "fr" -> listOf("fr-FR", "fr-CA", "fr")
        else -> listOf(language.speechTag, language.code)
    }.distinct()

    fun speechTags(): List<String> = (
        all.map { it.speechTag } + EXTRA_SPEECH_TAGS
        ).distinct()

    fun fallbackPartner(mine: AppLanguage): AppLanguage =
        if (mine.code == english.code) spanish else english

    private val EXTRA_SPEECH_TAGS = listOf(
        "en-GB",
        "es-ES",
        "fr-CA",
        "pt-PT",
        "zh-TW",
        "zh-HK",
        "yue-HK",
        "yue-Hant-HK",
        "cmn-Hans-CN",
        "cmn-Hant-TW",
        "ln-CD",
        "ln-CG",
        "iw-IL",
        "in-ID",
        "tl-PH",
        "nb-NO",
        "no-NO",
    )
}

data class LanguagePair(
    val mine: AppLanguage,
    val theirs: AppLanguage,
) {
    fun swapped(): LanguagePair = LanguagePair(theirs, mine)

    fun other(code: String): AppLanguage =
        if (Languages.normalize(code) == mine.code) theirs else mine
}
