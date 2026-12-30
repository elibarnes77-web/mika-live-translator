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
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.Languages
import kotlinx.coroutines.tasks.await

class OnDeviceTranslator {
    private val translators = mutableMapOf<String, Translator>()
    private val identifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(0.2f)
            .build(),
    )

    suspend fun ensureModels(pair: LanguagePair, onStatus: (String) -> Unit) {
        val needed = linkedSetOf(pair.mine.code, pair.theirs.code)
        for (code in needed) {
            if (code == Languages.english.code) continue
            onStatus("Downloading ${Languages.byCode(code).englishName}…")
            client(Languages.english.code, code).downloadModelIfNeeded(downloadConditions()).await()
            client(code, Languages.english.code).downloadModelIfNeeded(downloadConditions()).await()
        }
        if (pair.mine.code != Languages.english.code && pair.theirs.code != Languages.english.code) {
            onStatus("Preparing ${pair.mine.englishName} ↔ ${pair.theirs.englishName}…")
            client(pair.mine.code, pair.theirs.code).downloadModelIfNeeded(downloadConditions()).await()
            client(pair.theirs.code, pair.mine.code).downloadModelIfNeeded(downloadConditions()).await()
        } else {
            client(pair.mine.code, pair.theirs.code).downloadModelIfNeeded(downloadConditions()).await()
            client(pair.theirs.code, pair.mine.code).downloadModelIfNeeded(downloadConditions()).await()
        }
    }

    suspend fun detectLanguage(pair: LanguagePair, text: String): String? {
        val possible = identifier.identifyPossibleLanguages(text).await()
        val candidates = possible.map { it.languageTag to it.confidence }
        return ConversationLogic.pickDetectedLanguage(pair, candidates, text)
    }

    suspend fun translate(text: String, source: AppLanguage, target: AppLanguage): String {
        if (source.code == target.code) return text
        val translated = client(source.code, target.code).translate(text).await().trim()
        if (translated.isEmpty()) error("Translation came back empty.")
        return translated
    }

    fun close() {
        translators.values.forEach { it.close() }
        translators.clear()
        identifier.close()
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
