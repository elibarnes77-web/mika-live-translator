package com.livetranslator.app.domain

data class TranslationDecision(
    val source: AppLanguage,
    val target: AppLanguage,
    val spokenLanguageCode: String,
    val partnerLanguage: AppLanguage,
    val turn: ConversationTurn,
)

object ConversationLogic {
    fun decide(
        myLanguage: AppLanguage,
        partnerLanguage: AppLanguage,
        detectedCode: String?,
    ): TranslationDecision {
        val detected = Languages.known(detectedCode)
        val spoken = detected ?: myLanguage
        val partner = if (partnerLanguage.code == myLanguage.code) {
            Languages.fallbackPartner(myLanguage)
        } else {
            partnerLanguage
        }
        return if (spoken.code == myLanguage.code) {
            TranslationDecision(
                source = myLanguage,
                target = partner,
                spokenLanguageCode = myLanguage.code,
                partnerLanguage = partner,
                turn = ConversationTurn.YOU,
            )
        } else {
            TranslationDecision(
                source = spoken,
                target = myLanguage,
                spokenLanguageCode = spoken.code,
                partnerLanguage = spoken,
                turn = ConversationTurn.THEM,
            )
        }
    }

    fun pickDetectedLanguage(
        candidates: List<Pair<String, Float>>,
        transcript: String,
    ): String? {
        val ranked = candidates
            .mapNotNull { (code, confidence) ->
                val known = Languages.known(code) ?: return@mapNotNull null
                known.code to confidence
            }
            .sortedByDescending { it.second }

        val best = ranked.firstOrNull()
        if (best != null && best.second >= 0.35f) return best.first
        return heuristicLanguage(transcript)
    }

    fun chooseSpokenLanguage(
        recognizerCode: String?,
        transcriptCode: String?,
        myLanguage: AppLanguage,
        transcript: String = "",
        lastDetected: String? = null,
    ): String? {
        val recognizer = Languages.known(recognizerCode)?.code
        val transcriptLanguage = Languages.known(transcriptCode)?.code
        val shortUtterance = isShortUtterance(transcript)
        return when {
            recognizer != null && transcriptLanguage != null && recognizer == transcriptLanguage -> recognizer
            shortUtterance && recognizer != null -> recognizer
            transcriptLanguage != null -> transcriptLanguage
            recognizer != null -> recognizer
            else -> Languages.known(lastDetected)?.code
        } ?: myLanguage.code.takeIf {
            transcriptCode == null && recognizerCode == null && lastDetected == null
        }
    }

    internal fun heuristicLanguage(transcript: String): String? {
        val text = transcript.lowercase()
        if (text.isBlank()) return null
        val spanishMarks = listOf("ñ", "¿", "¡")
        val looksSpanish = spanishMarks.any { text.contains(it) } ||
            SPANISH_HINTS.any { Regex("\\b$it\\b").containsMatchIn(text) }
        val looksEnglish = ENGLISH_HINTS.any { Regex("\\b$it\\b").containsMatchIn(text) }
        return when {
            looksSpanish && !looksEnglish -> "es"
            looksEnglish && !looksSpanish -> "en"
            else -> null
        }
    }

    private fun isShortUtterance(transcript: String): Boolean {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) return false
        val words = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        return words < 3 || trimmed.length < 12
    }

    private val SPANISH_HINTS = listOf(
        "hola", "gracias", "por", "favor", "dónde", "donde", "qué",
        "cómo", "está", "usted", "buenos", "días", "adiós",
    )
    private val ENGLISH_HINTS = listOf(
        "hello", "thanks", "please", "where", "what", "how", "the", "you",
    )
}
