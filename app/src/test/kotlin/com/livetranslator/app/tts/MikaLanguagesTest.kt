package com.livetranslator.app.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MikaLanguagesTest {
    @Test
    fun mapsAppLanguagesOntoKitCodes() {
        assertEquals("en", MikaLanguages.kitCode("en-US"))
        assertEquals("es-US", MikaLanguages.kitCode("es-US"))
        assertEquals("fr", MikaLanguages.kitCode("fr-FR"))
        assertEquals("ja", MikaLanguages.kitCode("ja-JP"))
        assertEquals("zh-CN", MikaLanguages.kitCode("zh-CN"))
        assertEquals("yue", MikaLanguages.kitCode("zh-HK"))
        assertEquals("yue", MikaLanguages.kitCode("zh-MO"))
        assertEquals("yue", MikaLanguages.kitCode("yue-HK"))
        assertEquals("ru", MikaLanguages.kitCode("ru-RU"))
        assertEquals("pt-BR", MikaLanguages.kitCode("pt-BR"))
        assertEquals("ln", MikaLanguages.kitCode("ln-CD"))
        assertEquals("kg", MikaLanguages.kitCode("kg"))
        assertEquals("lua", MikaLanguages.kitCode("lua"))
        assertEquals("nl", MikaLanguages.kitCode("nl-NL"))
        assertEquals("no", MikaLanguages.kitCode("nb-NO"))
        assertNull(MikaLanguages.kitCode("gl-ES"))
    }

    @Test
    fun experimentalLanguagesStayMarked() {
        assertTrue(MikaLanguages.experimental("yue-HK"))
        assertTrue(MikaLanguages.experimental("ln"))
        assertTrue(MikaLanguages.experimental("kg"))
        assertTrue(MikaLanguages.experimental("lua"))
        assertFalse(MikaLanguages.experimental("es"))
        assertEquals("voice unavailable for this language", MikaLanguages.UNAVAILABLE)
    }
}
