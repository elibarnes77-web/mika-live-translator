package com.livetranslator.app.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCatalogTest {
    @Test
    fun everyConversationLanguageIsBuiltIn() {
        val codes = OfflineCatalog.languages.map { it.language.code }
        listOf("en", "es", "ja", "zh", "yue", "fr", "ru", "sw", "ln", "ar", "pt", "de", "hi", "ko", "it", "lua", "kg")
            .forEach { code -> assertTrue(code, code in codes) }
        assertTrue(OfflineCatalog.noteFor("yue").contains("Cantonese"))
        assertTrue(OfflineCatalog.noteFor("kg").contains("Kikongo"))
        assertTrue(OfflineCatalog.noteFor("lua").contains("Tshiluba"))
        assertTrue("nl" in codes)
        assertTrue(OfflineCatalog.languages.take(17).map { it.language.code } == listOf("en", "es", "fr", "de", "it", "pt", "zh", "yue", "ja", "ko", "ar", "hi", "ru", "sw", "ln", "kg", "lua"))
        assertTrue(OfflineCatalog.noteFor("en").startsWith("Full"))
        assertTrue(OfflineCatalog.noteFor("nl").startsWith("Accented voice"))
        assertTrue(Languages.matches(Languages.byCode("nl"), "neder"))
    }
}
