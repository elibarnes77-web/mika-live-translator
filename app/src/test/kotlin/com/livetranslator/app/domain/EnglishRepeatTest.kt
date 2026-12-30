package com.livetranslator.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishRepeatTest {
    @Test
    fun staysOffUntilEnabledAndSkipsAnEnglishTarget() {
        assertFalse(EnglishRepeat.needed(false, "es"))
        assertFalse(EnglishRepeat.needed(true, "en"))
        assertFalse(EnglishRepeat.needed(true, "en-US"))
        assertTrue(EnglishRepeat.needed(true, "es"))
        assertTrue(EnglishRepeat.needed(true, "ln"))
        assertTrue(EnglishRepeat.needed(true, "nl"))
    }

    @Test
    fun englishSpeechRepeatsTheTranscript() {
        assertTrue(EnglishRepeat.usesTranscript("en"))
        assertTrue(EnglishRepeat.usesTranscript("en-US"))
        assertFalse(EnglishRepeat.usesTranscript("es"))
        assertFalse(EnglishRepeat.usesTranscript("kg"))
        assertFalse(EnglishRepeat.usesTranscript("lua"))
    }

    @Test
    fun congoLanguagesReachEnglishThroughThePivot() {
        assertTrue(Languages.usesEnglishPivot("ln"))
        assertTrue(Languages.usesEnglishPivot("kg"))
        assertTrue(Languages.usesEnglishPivot("lua"))
        assertFalse(Languages.usesEnglishPivot("nl"))
    }
}
