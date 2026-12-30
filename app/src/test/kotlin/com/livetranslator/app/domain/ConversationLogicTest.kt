package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationLogicTest {
    private val pair = LanguagePair(Languages.english, Languages.spanish)

    @Test
    fun translatesDetectedLanguageToTheOtherSide() {
        val english = ConversationLogic.decide(pair, "en-US", null)
        assertEquals("en", english.source.code)
        assertEquals("es", english.target.code)

        val spanish = ConversationLogic.decide(pair, "es", null)
        assertEquals("es", spanish.source.code)
        assertEquals("en", spanish.target.code)
    }

    @Test
    fun fallsBackToExpectedTurnLanguage() {
        val decision = ConversationLogic.decide(pair, "und", "es")
        assertEquals("es", decision.source.code)
        assertEquals("en", decision.target.code)
    }

    @Test
    fun picksThePairLanguageWithHighestConfidence() {
        val detected = ConversationLogic.pickDetectedLanguage(
            pair,
            listOf("fr" to 0.9f, "es" to 0.7f, "en" to 0.2f),
            "hola",
        )
        assertEquals("es", detected)
    }

    @Test
    fun usesSpanishPunctuationWhenIdentificationIsWeak() {
        val detected = ConversationLogic.pickDetectedLanguage(
            pair,
            listOf("en" to 0.1f),
            "¿Dónde está el baño?",
        )
        assertEquals("es", detected)
    }

    @Test
    fun swapExchangesTheTwoLanguages() {
        val swapped = pair.swapped()
        assertEquals("es", swapped.mine.code)
        assertEquals("en", swapped.theirs.code)
    }

    @Test
    fun unknownLanguageWithoutHintsStaysUnresolved() {
        assertNull(ConversationLogic.pickDetectedLanguage(pair, emptyList(), "mmm"))
    }
}
