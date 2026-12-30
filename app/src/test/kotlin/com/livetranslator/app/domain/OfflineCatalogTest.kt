package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCatalogTest {
    @Test
    fun screenIncludesRequestedLanguagesAndMarksMissingOnesUnavailable() {
        val codes = OfflineCatalog.screenLanguages.map { it.language.code }
        listOf("en", "es", "ja", "zh", "yue", "fr", "ru", "sw", "ln", "ar", "pt", "de", "hi", "ko", "it", "lua", "kg")
            .forEach { code -> assertTrue(code, code in codes) }
        assertEquals(OfflineBackend.LINGALA_PACK, OfflineCatalog.requested.first { it.language.code == "ln" }.backend)
        assertEquals(OfflineBackend.ML_KIT, OfflineCatalog.requested.first { it.language.code == "yue" }.backend)
        OfflineCatalog.unavailable.forEach { language ->
            assertEquals(OfflineBackend.UNAVAILABLE, language.backend)
        }
        assertFalse(OfflineCatalog.downloadable().any { it.language.code == "ln" })
        assertTrue(OfflineCatalog.downloadable().any { it.language.code == "en" })
        assertTrue(OfflineCatalog.downloadable().any { it.language.code == "yue" })
    }

    @Test
    fun fullOfflineRequiresTranslateHearAndSpeak() {
        val language = OfflineCatalog.english
        val ready = LanguageOfflineStatus(language, CheckState.READY, CheckState.READY, CheckState.READY, "")
        val missingVoice = ready.copy(speak = CheckState.NEEDS_SYSTEM)
        assertTrue(ready.fullyOffline)
        assertFalse(missingVoice.fullyOffline)
    }
}
