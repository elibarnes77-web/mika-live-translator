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
        AppLanguage("sw", "sw-KE", "Swahili", "Kiswahili"),
        AppLanguage("ln", "ln-CD", "Lingala", "Lingála"),
        AppLanguage("kg", "kg-CD", "Kikongo", "Kikongo"),
        AppLanguage("lua", "lua-CD", "Tshiluba", "Tshiluba"),
    )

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
            else -> primary
        }
    }

    /** Cantonese is translated through Mandarin, then given Cantonese wording. */
    fun translateCode(code: String): String = if (normalize(code) == "yue") "zh" else (normalize(code) ?: code)

    fun usesEnglishPivot(code: String): Boolean = normalize(code) in setOf("ln", "kg", "lua")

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
