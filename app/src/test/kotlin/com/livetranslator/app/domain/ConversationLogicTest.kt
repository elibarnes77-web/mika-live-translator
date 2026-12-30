package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationLogicTest {
    private val english = Languages.english
    private val spanish = Languages.spanish
    private val french = Languages.byCode("fr")

    @Test
    fun otherLanguageTranslatesIntoMineAndBecomesThePartner() {
        val decision = ConversationLogic.decide(english, spanish, "fr")
        assertEquals("fr", decision.source.code)
        assertEquals("en", decision.target.code)
        assertEquals("fr", decision.partnerLanguage.code)
        assertEquals(ConversationTurn.THEM, decision.turn)
    }

    @Test
    fun mySpeechTranslatesIntoTheMostRecentPartnerLanguage() {
        val decision = ConversationLogic.decide(english, french, "en")
        assertEquals("en", decision.source.code)
        assertEquals("fr", decision.target.code)
        assertEquals(ConversationTurn.YOU, decision.turn)
    }

    @Test
    fun thirdLanguageMidConversationReplacesThePartner() {
        val afterFrench = ConversationLogic.decide(english, spanish, "fr-FR")
        val myReply = ConversationLogic.decide(english, afterFrench.partnerLanguage, "en-US")
        assertEquals("fr", myReply.target.code)
    }

    @Test
    fun autoStillSendsMySpeechIntoTheLastDetectedLanguage() {
        val decision = ConversationLogic.decide(english, french, "en", theirOverride = null)
        assertEquals("fr", decision.target.code)
        assertEquals(ConversationTurn.YOU, decision.turn)
    }

    @Test
    fun pickedLanguageOverridesOnlyMyOutgoingSpeech() {
        val decision = ConversationLogic.decide(english, spanish, "en", theirOverride = french)
        assertEquals("fr", decision.target.code)
        assertEquals("es", decision.partnerLanguage.code)
        assertEquals(ConversationTurn.YOU, decision.turn)
    }

    @Test
    fun incomingSpeechStillTranslatesIntoMyLanguageWhenOverridden() {
        val decision = ConversationLogic.decide(english, spanish, "de", theirOverride = french)
        assertEquals("de", decision.source.code)
        assertEquals("en", decision.target.code)
        assertEquals("de", decision.partnerLanguage.code)
        assertEquals(ConversationTurn.THEM, decision.turn)
    }

    @Test
    fun switchingBackToAutoUsesTheLastDetectedLanguage() {
        val locked = ConversationLogic.decide(english, spanish, "en", theirOverride = french)
        assertEquals("fr", locked.target.code)
        val auto = ConversationLogic.decide(english, spanish, "en", theirOverride = null)
        assertEquals("es", auto.target.code)
    }

    @Test
    fun picksAnySupportedLanguageWithHighestConfidence() {
        val detected = ConversationLogic.pickDetectedLanguage(
            listOf("de" to 0.9f, "es" to 0.2f),
            "Guten Tag",
        )
        assertEquals("de", detected)
    }

    @Test
    fun transcriptLanguageWinsWhenRecognizerDisagrees() {
        val chosen = ConversationLogic.chooseSpokenLanguage("en", "es", english)
        assertEquals("es", chosen)
    }

    @Test
    fun shortUtteranceTrustsTheRecognizerLanguage() {
        val chosen = ConversationLogic.chooseSpokenLanguage(
            recognizerCode = "es-US",
            transcriptCode = "en",
            myLanguage = english,
            transcript = "Hola",
        )
        assertEquals("es", chosen)
    }

    @Test
    fun longerTranscriptWinsWhenRecognizerDisagrees() {
        val chosen = ConversationLogic.chooseSpokenLanguage(
            recognizerCode = "en",
            transcriptCode = "fr",
            myLanguage = english,
            transcript = "Bonjour, où est la gare?",
        )
        assertEquals("fr", chosen)
    }

    @Test
    fun unresolvedUtteranceKeepsTheLastDetectedLanguage() {
        val chosen = ConversationLogic.chooseSpokenLanguage(
            recognizerCode = null,
            transcriptCode = null,
            myLanguage = english,
            transcript = "mmm",
            lastDetected = "fr",
        )
        assertEquals("fr", chosen)
    }

    @Test
    fun unknownLanguageWithoutHintsStaysUnresolved() {
        assertNull(ConversationLogic.pickDetectedLanguage(emptyList(), "mmm"))
    }

    @Test
    fun mapsSpeechAliasesOntoTranslateCodes() {
        assertEquals("zh", Languages.normalize("cmn-Hans-CN"))
        assertEquals("yue", Languages.normalize("zh-HK"))
        assertEquals("kg", Languages.normalize("kg-CD"))
        assertEquals("lua", Languages.normalize("lua-CD"))
        assertEquals("yue", Languages.normalize("yue-Hant-HK"))
        assertEquals("ln", Languages.normalize("lin"))
        assertEquals("en", Languages.normalize("<|en|>"))
        assertEquals("es", Languages.normalize("<|es|>"))
        assertEquals("zh", Languages.translateCode("yue"))
    }

    @Test
    fun cantoneseParticlesAreDetectedSeparatelyFromMandarin() {
        assertEquals("yue", ConversationLogic.pickDetectedLanguage(listOf("zh" to 0.9f), "你喺邊度呀？我唔知。"))
        assertEquals("zh", ConversationLogic.pickDetectedLanguage(listOf("zh" to 0.9f), "你好，火车站在哪里？"))
    }

    @Test
    fun lingalaHintsAreDetectedWithoutMlKit() {
        assertEquals("ln", ConversationLogic.pickDetectedLanguage(emptyList(), "Mbote, nazali malamu mingi"))
        assertEquals(true, ConversationLogic.preferLingalaTranscript("hello there", "nazali malamu mingi", "en"))
        assertEquals(false, ConversationLogic.preferLingalaTranscript("Where is the station?", "hello", "en"))
    }
}
