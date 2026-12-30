package com.livetranslator.app.domain

data class TranslationDecision(
    val source: AppLanguage,
    val target: AppLanguage,
    val spokenLanguageCode: String,
)

object ConversationLogic {
    fun decide(
        pair: LanguagePair,
        detectedCode: String?,
        expectedCode: String?,
    ): TranslationDecision {
        val detected = Languages.normalize(detectedCode)
        val expected = Languages.normalize(expectedCode)
        val spoken = when {
            detected == pair.mine.code || detected == pair.theirs.code -> detected
            expected == pair.mine.code || expected == pair.theirs.code -> expected
            else -> pair.mine.code
        }
        val source = if (spoken == pair.theirs.code) pair.theirs else pair.mine
        val target = pair.other(source.code)
        return TranslationDecision(source, target, source.code)
    }

    fun pickDetectedLanguage(
        pair: LanguagePair,
        candidates: List<Pair<String, Float>>,
        transcript: String,
    ): String? {
        val ranked = candidates
            .mapNotNull { (code, confidence) ->
                val normalized = Languages.normalize(code) ?: return@mapNotNull null
                if (normalized != pair.mine.code && normalized != pair.theirs.code) return@mapNotNull null
                normalized to confidence
            }
            .sortedByDescending { it.second }

        val best = ranked.firstOrNull()
        if (best != null && best.second >= 0.35f) return best.first

        return heuristicLanguage(pair, transcript)
    }

    internal fun heuristicLanguage(pair: LanguagePair, transcript: String): String? {
        val text = transcript.lowercase()
        if (text.isBlank()) return null
        val spanishMarks = listOf("ñ", "¿", "¡", "á", "é", "í", "ó", "ú")
        val looksSpanish = spanishMarks.any { text.contains(it) } ||
            SPANISH_HINTS.any { Regex("\\b$it\\b").containsMatchIn(text) }
        val looksEnglish = ENGLISH_HINTS.any { Regex("\\b$it\\b").containsMatchIn(text) }
        val pairHasSpanish = pair.mine.code == "es" || pair.theirs.code == "es"
        val pairHasEnglish = pair.mine.code == "en" || pair.theirs.code == "en"
        return when {
            pairHasSpanish && looksSpanish && !looksEnglish -> "es"
            pairHasEnglish && looksEnglish && !looksSpanish -> "en"
            else -> null
        }
    }

    private val SPANISH_HINTS = listOf(
        "hola", "gracias", "por", "favor", "dónde", "donde", "qué", "que",
        "cómo", "como", "está", "esta", "usted", "buenos", "días", "adios", "adiós",
    )
    private val ENGLISH_HINTS = listOf(
        "hello", "thanks", "please", "where", "what", "how", "the", "you", "is", "are",
    )
}
