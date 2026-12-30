package com.livetranslator.app.translate

import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.ConversationLogic
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.models.ModelStore
import java.io.File

class BundledTranslator(private val store: ModelStore) : AutoCloseable {
    private var m2m: NativeMt? = null
    private val opus = mutableMapOf<String, NativeMt>()
    var computeType: String = "int8"
        private set

    @Synchronized
    fun prepare() {
        if (m2m != null) return
        val dir = store.m2mDir()
        val spm = File(dir, "sentencepiece.bpe.model").absolutePath
        m2m = openChecked(dir, spm, spm)
    }

    suspend fun ensurePair(source: AppLanguage, target: AppLanguage, onStatus: (String) -> Unit) {
        if (source.code == target.code) return
        onStatus("Translating on this phone")
        prepare()
    }

    fun detectLanguage(text: String): String? = ConversationLogic.heuristicLanguage(text)
        ?: ConversationLogic.pickDetectedLanguage(emptyList(), text)

    @Synchronized
    fun translate(text: String, source: AppLanguage, target: AppLanguage): String {
        if (source.code == target.code) return text
        prepare()
        val from = Languages.normalize(source.code) ?: source.code
        val to = Languages.normalize(target.code) ?: target.code
        val translated = when {
            Languages.usesEnglishPivot(from) || Languages.usesEnglishPivot(to) -> pivot(text, from, to)
            else -> m2m(text, Languages.translateCode(from), Languages.translateCode(to))
        }
        val worded = if (to == "yue") CantoneseWording.apply(translated) else translated
        if (worded.isBlank()) error("Translation came back empty.")
        return worded
    }

    private fun pivot(text: String, from: String, to: String): String {
        val english = if (from == "en") text else toEnglish(text, from)
        if (to == "en") return english
        return fromEnglish(english, to)
    }

    private fun toEnglish(text: String, from: String): String = when (from) {
        "ln", "kg", "lua" -> opus("$from-en", text)
        "yue" -> m2m(text, "zh", "en")
        else -> m2m(text, from, "en")
    }

    private fun fromEnglish(text: String, to: String): String = when (to) {
        "ln", "kg", "lua" -> opus("en-$to", text)
        "yue", "zh" -> m2m(text, "en", "zh")
        else -> m2m(text, "en", to)
    }

    private fun m2m(text: String, source: String, target: String): String {
        val engine = m2m ?: error("Translator is not ready.")
        return engine.translate(text, "__${source}__", "__${target}__", addEos = true)
    }

    private fun opus(direction: String, text: String): String {
        val name = "opus-mt-$direction"
        val engine = opus.getOrPut(name) {
            val dir = store.opusDir(name)
            openOpus(dir)
        }
        return engine.translate(text, "", "", addEos = true)
    }

    private fun openChecked(dir: File, sourceSpm: String, targetSpm: String): NativeMt {
        val int8 = NativeMt.load(dir.absolutePath, sourceSpm, targetSpm, "int8")
        val probe = runCatching {
            int8.translate("Where is the train station?", "__en__", "__es__", addEos = true)
        }.getOrDefault("")
        if (probe.contains("estaci", ignoreCase = true)) {
            computeType = "int8"
            return int8
        }
        int8.close()
        computeType = "int16"
        return NativeMt.load(dir.absolutePath, sourceSpm, targetSpm, "int16")
    }

    private fun openOpus(dir: File): NativeMt {
        val source = File(dir, "source.spm").absolutePath
        val target = File(dir, "target.spm").absolutePath
        return NativeMt.load(dir.absolutePath, source, target, computeType)
    }

    @Synchronized
    override fun close() {
        m2m?.close()
        m2m = null
        opus.values.forEach { it.close() }
        opus.clear()
    }
}
