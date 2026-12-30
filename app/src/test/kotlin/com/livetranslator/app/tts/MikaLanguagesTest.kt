package com.livetranslator.app.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MikaLanguagesTest {
    @Test
    fun mikaSpeaksSupportedLanguages() {
        assertTrue(MikaLanguages.supports("en"))
        assertTrue(MikaLanguages.supports("en-US"))
        assertTrue(MikaLanguages.supports("es"))
        assertTrue(MikaLanguages.supports("fr-FR"))
        assertTrue(MikaLanguages.supports("ja"))
        assertTrue(MikaLanguages.supports("zh"))
        assertTrue(MikaLanguages.supports("ru"))
        assertFalse(MikaLanguages.supports("ln"))
        assertFalse(MikaLanguages.supports("gl"))
    }

    @Test
    fun noteExplainsMikaAndFallback() {
        assertEquals(
            "Mika speaks every language. The phone voice is used only if her voice cannot start.",
            MikaLanguages.note(true),
        )
        assertEquals("Mika's voice is starting.", MikaLanguages.note(false))
    }
}
