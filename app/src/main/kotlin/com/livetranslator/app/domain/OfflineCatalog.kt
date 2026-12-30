package com.livetranslator.app.domain

enum class OfflineBackend {
    ML_KIT,
    LINGALA_PACK,
    UNAVAILABLE,
}

data class OfflineLanguage(
    val language: AppLanguage,
    val backend: OfflineBackend,
    val note: String,
)

enum class CheckState {
    READY,
    MISSING,
    NEEDS_SYSTEM,
    UNAVAILABLE,
    CHECKING,
}

data class LanguageOfflineStatus(
    val language: OfflineLanguage,
    val translate: CheckState,
    val hear: CheckState,
    val speak: CheckState,
    val detail: String,
) {
    val fullyOffline: Boolean
        get() = translate == CheckState.READY && hear == CheckState.READY && speak == CheckState.READY
}

object OfflineCatalog {
    val english = OfflineLanguage(
        Languages.english,
        OfflineBackend.ML_KIT,
        "Needed so other languages can translate to and from English offline.",
    )

    val requested: List<OfflineLanguage> = listOf(
        entry("es", "Uses the Spanish translation pack. Hear and Speak need the phone's offline Spanish speech and voice."),
        entry("ja", "Uses the Japanese translation pack. Hear and Speak need the phone's offline Japanese speech and voice."),
        entry("zh", "Mandarin uses the Chinese translation pack. Hear and Speak use Mandarin when the phone has them."),
        OfflineLanguage(
            Languages.byCode("yue"),
            OfflineBackend.ML_KIT,
            "Cantonese stays a separate spoken language. Translation uses the Chinese pack, because ML Kit has no Cantonese model. Hear and Speak use Cantonese (Hong Kong) when the phone has them.",
        ),
        entry("fr", "Uses the French translation pack. Hear and Speak need the phone's offline French speech and voice."),
        entry("ru", "Uses the Russian translation pack. Hear and Speak need the phone's offline Russian speech and voice."),
        entry("sw", "Uses the Swahili translation pack. Hear and Speak need the phone's offline Swahili speech and voice."),
        OfflineLanguage(
            Languages.byCode("ln"),
            OfflineBackend.LINGALA_PACK,
            "Optional pack, about 1.7 GB on Wi-Fi. Lingala is not in ML Kit. The pack adds Lingala hearing, translation with English and French, and a Lingala voice.",
        ),
        entry("ar", "Uses the Arabic translation pack. Hear and Speak need the phone's offline Arabic speech and voice."),
        entry("pt", "Uses the Portuguese translation pack. Hear and Speak need the phone's offline Portuguese speech and voice."),
        entry("de", "Uses the German translation pack. Hear and Speak need the phone's offline German speech and voice."),
        entry("hi", "Uses the Hindi translation pack. Hear and Speak need the phone's offline Hindi speech and voice."),
        entry("ko", "Uses the Korean translation pack. Hear and Speak need the phone's offline Korean speech and voice."),
        entry("it", "Uses the Italian translation pack. Hear and Speak need the phone's offline Italian speech and voice."),
    )

    val unavailable: List<OfflineLanguage> = listOf(
        OfflineLanguage(
            AppLanguage("lua", "lua-CD", "Tshiluba", "Tshiluba"),
            OfflineBackend.UNAVAILABLE,
            "Not yet available. A free offline set for hearing, translation, and speaking was not found.",
        ),
        OfflineLanguage(
            AppLanguage("kg", "kg-CD", "Kikongo", "Kikongo"),
            OfflineBackend.UNAVAILABLE,
            "Not yet available. A free offline set for hearing, translation, and speaking was not found.",
        ),
    )

    val screenLanguages: List<OfflineLanguage> = listOf(english) + requested + unavailable

    fun downloadable(): List<OfflineLanguage> =
        screenLanguages.filter { it.backend == OfflineBackend.ML_KIT }

    private fun entry(code: String, note: String) = OfflineLanguage(
        Languages.byCode(code),
        OfflineBackend.ML_KIT,
        note,
    )
}
