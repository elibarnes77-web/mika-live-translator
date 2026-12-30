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
import com.livetranslator.app.domain.Languages
import kotlinx.coroutines.tasks.await

class OnDeviceTranslator(
    private val lingala: LingalaTranslator? = null,
) {
    private val translators = mutableMapOf<String, Translator>()
    private val readyPairs = mutableSetOf<String>()
    private val identifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(0.2f)
            .build(),
    )

    suspend fun ensurePair(source: AppLanguage, target: AppLanguage, onStatus: (String) -> Unit) {
        if (source.code == target.code) return
        if (Languages.usesLingalaPack(source.code) || Languages.usesLingalaPack(target.code)) {
            if (lingala?.ready() != true) error("Download the Lingala pack on Wi-Fi first.")
            val pivotSource = if (Languages.usesLingalaPack(source.code)) Languages.english else source
            val pivotTarget = if (Languages.usesLingalaPack(target.code)) Languages.english else target
            if (pivotSource.code != "en" || pivotTarget.code != "en") {
                downloadMlKit(pivotSource, Languages.english)
                downloadMlKit(Languages.english, pivotTarget)
            }
            return
        }
        val key = "${source.code}>${target.code}"
        if (key in readyPairs && "${target.code}>${source.code}" in readyPairs) return
        onStatus("Downloading ${source.englishName} and ${target.englishName}…")
        download(source, target)
        download(target, source)
    }

    suspend fun detectLanguage(text: String): String? {
        if (text.isBlank()) return null
        ConversationLogic.heuristicLanguage(text)?.let { hinted ->
            if (hinted == "ln" || hinted == "yue") return hinted
        }
        val possible = identifier.identifyPossibleLanguages(text).await()
        val candidates = possible.map { it.languageTag to it.confidence }
        return ConversationLogic.pickDetectedLanguage(candidates, text)
    }

    suspend fun translate(text: String, source: AppLanguage, target: AppLanguage): String {
        if (source.code == target.code) return text
        ensurePair(source, target) {}
        if (Languages.usesLingalaPack(source.code) || Languages.usesLingalaPack(target.code)) {
            val translator = lingala ?: error("Download the Lingala pack on Wi-Fi first.")
            return translator.translate(text, source, target) { phrase, from, to ->
                mlKitTranslate(phrase, from, to)
            }
        }
        val translated = mlKitTranslate(text, source.code, target.code)
        if (translated.isEmpty()) error("Translation came back empty.")
        return translated
    }

    private suspend fun mlKitTranslate(text: String, source: String, target: String): String {
        val from = Languages.translateCode(source)
        val to = Languages.translateCode(target)
        if (from == to) return text
        downloadMlKit(Languages.byCode(from), Languages.byCode(to))
        return client(from, to).translate(text).await().trim()
    }

    private suspend fun downloadMlKit(source: AppLanguage, target: AppLanguage) {
        if (source.code == target.code) return
        download(source, target)
    }

    fun close() {
        translators.values.forEach { it.close() }
        translators.clear()
        readyPairs.clear()
        identifier.close()
    }

    private suspend fun download(source: AppLanguage, target: AppLanguage) {
        val from = Languages.translateCode(source.code)
        val to = Languages.translateCode(target.code)
        client(from, to).downloadModelIfNeeded(downloadConditions()).await()
        readyPairs += "${source.code}>${target.code}"
    }

    private fun client(source: String, target: String): Translator {
        val key = "$source>$target"
        return translators.getOrPut(key) {
            val sourceLang = TranslateLanguage.fromLanguageTag(Languages.translateCode(source))
                ?: error("Unsupported language: $source")
            val targetLang = TranslateLanguage.fromLanguageTag(Languages.translateCode(target))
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
