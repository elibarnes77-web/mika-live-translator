package com.livetranslator.app.domain

data class AppLanguage(
    val code: String,
    val speechTag: String,
    val englishName: String,
    val nativeName: String,
)

enum class SpeechSupport(val label: String) {
    FULL("Full"),
    ACCENTED("Accented voice"),
    TEXT_ONLY("Text only"),
}

object Languages {
    val english = AppLanguage("en", "en-US", "English", "English")
    val spanish = AppLanguage("es", "es-US", "Spanish", "Español")

    val current: List<AppLanguage> = listOf(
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
        AppLanguage("sw", "sw-KE", "Swahili", "Kiswahili"),
        AppLanguage("ln", "ln-CD", "Lingala", "Lingála"),
        AppLanguage("kg", "kg-CD", "Kikongo", "Kikongo"),
        AppLanguage("lua", "lua-CD", "Tshiluba", "Tshiluba"),
    )

    val more: List<AppLanguage> = listOf(
        AppLanguage("af", "af-ZA", "Afrikaans", "Afrikaans"),
        AppLanguage("sq", "sq-AL", "Albanian", "Shqip"),
        AppLanguage("am", "am-ET", "Amharic", "አማርኛ"),
        AppLanguage("hy", "hy-AM", "Armenian", "Հայերեն"),
        AppLanguage("az", "az-AZ", "Azerbaijani", "Azərbaycan"),
        AppLanguage("ba", "ba-RU", "Bashkir", "Башҡортса"),
        AppLanguage("be", "be-BY", "Belarusian", "Беларуская"),
        AppLanguage("bn", "bn-BD", "Bengali", "বাংলা"),
        AppLanguage("bs", "bs-BA", "Bosnian", "Bosanski"),
        AppLanguage("bg", "bg-BG", "Bulgarian", "Български"),
        AppLanguage("my", "my-MM", "Burmese", "မြန်မာ"),
        AppLanguage("ca", "ca-ES", "Catalan", "Català"),
        AppLanguage("hr", "hr-HR", "Croatian", "Hrvatski"),
        AppLanguage("cs", "cs-CZ", "Czech", "Čeština"),
        AppLanguage("da", "da-DK", "Danish", "Dansk"),
        AppLanguage("nl", "nl-NL", "Dutch", "Nederlands"),
        AppLanguage("et", "et-EE", "Estonian", "Eesti"),
        AppLanguage("fi", "fi-FI", "Finnish", "Suomi"),
        AppLanguage("ka", "ka-GE", "Georgian", "ქართული"),
        AppLanguage("el", "el-GR", "Greek", "Ελληνικά"),
        AppLanguage("gu", "gu-IN", "Gujarati", "ગુજરાતી"),
        AppLanguage("ht", "ht-HT", "Haitian Creole", "Kreyòl ayisyen"),
        AppLanguage("he", "he-IL", "Hebrew", "עברית"),
        AppLanguage("hu", "hu-HU", "Hungarian", "Magyar"),
        AppLanguage("is", "is-IS", "Icelandic", "Íslenska"),
        AppLanguage("id", "id-ID", "Indonesian", "Bahasa Indonesia"),
        AppLanguage("kn", "kn-IN", "Kannada", "ಕನ್ನಡ"),
        AppLanguage("kk", "kk-KZ", "Kazakh", "Қазақша"),
        AppLanguage("lv", "lv-LV", "Latvian", "Latviešu"),
        AppLanguage("lt", "lt-LT", "Lithuanian", "Lietuvių"),
        AppLanguage("lb", "lb-LU", "Luxembourgish", "Lëtzebuergesch"),
        AppLanguage("mk", "mk-MK", "Macedonian", "Македонски"),
        AppLanguage("ms", "ms-MY", "Malay", "Bahasa Melayu"),
        AppLanguage("ml", "ml-IN", "Malayalam", "മലയാളം"),
        AppLanguage("mr", "mr-IN", "Marathi", "मराठी"),
        AppLanguage("ne", "ne-NP", "Nepali", "नेपाली"),
        AppLanguage("no", "nb-NO", "Norwegian", "Norsk"),
        AppLanguage("fa", "fa-IR", "Persian", "فارسی"),
        AppLanguage("pl", "pl-PL", "Polish", "Polski"),
        AppLanguage("pa", "pa-IN", "Punjabi", "ਪੰਜਾਬੀ"),
        AppLanguage("ro", "ro-RO", "Romanian", "Română"),
        AppLanguage("sr", "sr-RS", "Serbian", "Српски"),
        AppLanguage("sd", "sd-PK", "Sindhi", "سنڌي"),
        AppLanguage("si", "si-LK", "Sinhala", "සිංහල"),
        AppLanguage("sk", "sk-SK", "Slovak", "Slovenčina"),
        AppLanguage("sl", "sl-SI", "Slovenian", "Slovenščina"),
        AppLanguage("sv", "sv-SE", "Swedish", "Svenska"),
        AppLanguage("ta", "ta-IN", "Tamil", "தமிழ்"),
        AppLanguage("th", "th-TH", "Thai", "ไทย"),
        AppLanguage("tr", "tr-TR", "Turkish", "Türkçe"),
        AppLanguage("uk", "uk-UA", "Ukrainian", "Українська"),
        AppLanguage("ur", "ur-PK", "Urdu", "اردو"),
        AppLanguage("uz", "uz-UZ", "Uzbek", "Oʻzbek"),
        AppLanguage("vi", "vi-VN", "Vietnamese", "Tiếng Việt"),
        AppLanguage("cy", "cy-GB", "Welsh", "Cymraeg"),
    ).sortedBy { it.englishName }

    val all: List<AppLanguage> = current + more

    fun byCode(code: String): AppLanguage =
        known(code) ?: english

    fun known(code: String?): AppLanguage? {
        val normalized = normalize(code) ?: return null
        return all.firstOrNull { it.code == normalized }
    }

    fun normalize(code: String?): String? {
        if (code.isNullOrBlank() || code.equals("und", ignoreCase = true)) return null
        var tag = code.trim().replace('_', '-')
        if (tag.startsWith("<|") && tag.endsWith("|>") && tag.length > 4) {
            tag = tag.substring(2, tag.length - 2)
        }
        val primary = tag.substringBefore('-').lowercase()
        val region = tag.substringAfter('-', missingDelimiterValue = "").substringBefore('-').uppercase()
        return when {
            primary == "yue" -> "yue"
            primary == "zh" && region in setOf("HK", "MO") -> "yue"
            primary == "cmn" -> "zh"
            primary == "lin" -> "ln"
            primary == "kng" || primary == "kwy" || primary == "kon" -> "kg"
            primary == "lu" -> "lua"
            primary == "nb" || primary == "nn" -> "no"
            primary == "iw" -> "he"
            primary == "in" -> "id"
            else -> primary
        }
    }

    /** Cantonese is translated through Mandarin, then given Cantonese wording. */
    fun translateCode(code: String): String = if (normalize(code) == "yue") "zh" else (normalize(code) ?: code)

    fun usesEnglishPivot(code: String): Boolean = normalize(code) in setOf("ln", "kg", "lua")

    fun speechSupport(code: String): SpeechSupport {
        val normalized = normalize(code) ?: return SpeechSupport.TEXT_ONLY
        if (known(normalized) == null) return SpeechSupport.TEXT_ONLY
        return if (normalized == "en") SpeechSupport.FULL else SpeechSupport.ACCENTED
    }

    fun matches(language: AppLanguage, query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return language.englishName.contains(needle, ignoreCase = true) ||
            language.nativeName.contains(needle, ignoreCase = true) ||
            language.code.contains(needle, ignoreCase = true)
    }

    fun speechTags(): List<String> = all.map { it.speechTag }

    fun fallbackPartner(mine: AppLanguage): AppLanguage =
        if (mine.code == english.code) spanish else english
}

data class LanguagePair(
    val mine: AppLanguage,
    val theirs: AppLanguage,
) {
    fun swapped(): LanguagePair = LanguagePair(theirs, mine)

    fun other(code: String): AppLanguage =
        if (Languages.normalize(code) == mine.code) theirs else mine
}
