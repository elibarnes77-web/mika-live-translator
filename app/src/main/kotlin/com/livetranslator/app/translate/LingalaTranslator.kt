package com.livetranslator.app.translate

import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.offline.LingalaPack
import com.livetranslator.app.offline.OnnxRuntimeLoader
import java.io.File

class LingalaTranslator(private val pack: LingalaPack) : AutoCloseable {
    private var enLn: MarianTranslator? = null
    private var frLn: MarianTranslator? = null
    private var lnEn: MarianTranslator? = null

    fun ready(): Boolean = pack.translationReady()

    suspend fun translate(
        text: String,
        source: AppLanguage,
        target: AppLanguage,
        pivot: suspend (String, String, String) -> String,
    ): String {
        if (!ready()) error("Download the Lingala pack on Wi-Fi first.")
        val from = Languages.normalize(source.code)
        val to = Languages.normalize(target.code)
        return when {
            from == "ln" && to == "en" -> lnToEn(text)
            from == "en" && to == "ln" -> enToLn(text)
            from == "fr" && to == "ln" -> frToLn(text)
            from == "ln" && to == "fr" -> pivot(lnToEn(text), "en", "fr")
            from == "ln" -> pivot(lnToEn(text), "en", Languages.translateCode(to ?: target.code))
            to == "ln" && from == "zh" || to == "ln" && from == "yue" -> enToLn(pivot(text, "zh", "en"))
            to == "ln" -> enToLn(pivot(text, Languages.translateCode(from ?: source.code), "en"))
            else -> error("Lingala translation needs Lingala on one side.")
        }.trim().ifEmpty { error("Lingala translation came back empty.") }
    }

    private fun enToLn(text: String): String = engine("en-ln", MarianTranslator.Format.OPTIMUM) { enLn }.translate(text)

    private fun frToLn(text: String): String = engine("fr-ln", MarianTranslator.Format.OPTIMUM) { frLn }.translate(text)

    private fun lnToEn(text: String): String = engine("ln-en", MarianTranslator.Format.YELLOWMIST) { lnEn }.translate(text)

    private fun engine(name: String, format: MarianTranslator.Format, current: () -> MarianTranslator?): MarianTranslator {
        current()?.let { return it }
        val created = MarianTranslator(OnnxRuntimeLoader.environment(), File(pack.directory(), "translate/$name"), format)
        when (name) {
            "en-ln" -> enLn = created
            "fr-ln" -> frLn = created
            else -> lnEn = created
        }
        return created
    }

    override fun close() {
        enLn?.close()
        frLn?.close()
        lnEn?.close()
        enLn = null
        frLn = null
        lnEn = null
    }
}
