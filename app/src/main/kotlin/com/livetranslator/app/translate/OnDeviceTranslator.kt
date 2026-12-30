package com.livetranslator.app.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.ConversationLogic
import kotlinx.coroutines.tasks.await

class OnDeviceTranslator {
    private val translators = mutableMapOf<String, Translator>()
    private val readyPairs = mutableSetOf<String>()
    private val identifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(0.2f)
            .build(),
    )

    suspend fun ensurePair(source: AppLanguage, target: AppLanguage, onStatus: (String) -> Unit) {
        if (source.code == target.code) return
        val key = "${source.code}>${target.code}"
        if (key in readyPairs && "${target.code}>${source.code}" in readyPairs) return
        onStatus("Downloading ${source.englishName} and ${target.englishName}…")
        download(source, target)
        download(target, source)
    }

    suspend fun detectLanguage(text: String): String? {
        if (text.isBlank()) return null
        val possible = identifier.identifyPossibleLanguages(text).await()
        val candidates = possible.map { it.languageTag to it.confidence }
        return ConversationLogic.pickDetectedLanguage(candidates, text)
    }

    suspend fun translate(text: String, source: AppLanguage, target: AppLanguage): String {
        if (source.code == target.code) return text
        ensurePair(source, target) {}
        val translated = client(source.code, target.code).translate(text).await().trim()
        if (translated.isEmpty()) error("Translation came back empty.")
        return translated
    }

    fun close() {
        translators.values.forEach { it.close() }
        translators.clear()
        readyPairs.clear()
        identifier.close()
    }

    private suspend fun download(source: AppLanguage, target: AppLanguage) {
        client(source.code, target.code).downloadModelIfNeeded(downloadConditions()).await()
        readyPairs += "${source.code}>${target.code}"
    }

    private fun client(source: String, target: String): Translator {
        val key = "$source>$target"
        return translators.getOrPut(key) {
            val sourceLang = TranslateLanguage.fromLanguageTag(source)
                ?: error("Unsupported language: $source")
            val targetLang = TranslateLanguage.fromLanguageTag(target)
                ?: error("Unsupported language: $target")
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(sourceLang)
                    .setTargetLanguage(targetLang)
                    .build(),
            )
        }
    }

    private fun downloadConditions(): DownloadConditions =
        DownloadConditions.Builder().build()
}
