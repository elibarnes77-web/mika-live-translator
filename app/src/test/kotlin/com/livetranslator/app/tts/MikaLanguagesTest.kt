package com.livetranslator.app.tts

import com.livetranslator.app.domain.VoiceChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MikaLanguagesTest {
    @Test
    fun mikaSpeaksEnglishOnly() {
        assertTrue(MikaLanguages.supports("en"))
        assertTrue(MikaLanguages.supports("en-US"))
        assertFalse(MikaLanguages.supports("es"))
        assertFalse(MikaLanguages.supports("fr-FR"))
        assertFalse(MikaLanguages.supports("ln"))
    }

    @Test
    fun defaultVoiceIsMika() {
        assertEquals(VoiceChoice.MIKA, VoiceChoice.entries.first())
        assertTrue(VoiceChoice.MIKA.usesMika)
        assertTrue(VoiceChoice.MIKA_SOFT.usesMika)
        assertFalse(VoiceChoice.SYSTEM.usesMika)
    }

    @Test
    fun noteExplainsEnglishAndFallback() {
        assertEquals("Mika speaks English. Other languages use the phone voice.", MikaLanguages.note(true, true))
        assertEquals("Mika's voice is not ready. Using the phone voice.", MikaLanguages.note(true, false))
        assertEquals("Using the phone voice.", MikaLanguages.note(false, true))
    }
}
