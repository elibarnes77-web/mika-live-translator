package com.livetranslator.app.domain

data class VoiceChoice(
    val id: String,
    val label: String,
    val detail: String,
    val file: String,
    val engine: String,
    val speed: Float,
    val ratio: Double,
    val clauseMs: Int,
    val sentenceMs: Int,
    val lengthen: Boolean,
)

object Voices {
    @Volatile
    private var bundled: List<VoiceChoice> = loadBundledCatalog()

    @Volatile
    private var imported: List<VoiceChoice> = emptyList()

    val jasmine: VoiceChoice get() = known("jasmine")
    val all: List<VoiceChoice> get() = bundled + imported

    fun install(text: String) {
        bundled = parse(text)
    }

    fun installImported(voices: List<VoiceChoice>) {
        imported = voices.filter { it.id.startsWith("import-") }
    }

    fun isImported(id: String): Boolean = id.startsWith("import-")

    fun known(id: String?): VoiceChoice =
        all.firstOrNull { it.id == id } ?: bundled.first()

    fun parse(text: String): List<VoiceChoice> {
        val voices = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { line ->
                val parts = line.split('|')
                require(parts.size == 10) { "Bad voice line: $line" }
                VoiceChoice(
                    id = parts[0],
                    file = parts[1],
                    engine = parts[2],
                    speed = parts[3].toFloat(),
                    ratio = parts[4].toDouble(),
                    clauseMs = parts[5].toInt(),
                    sentenceMs = parts[6].toInt(),
                    lengthen = parts[7].toBooleanStrict(),
                    label = parts[8],
                    detail = parts[9],
                )
            }
            .toList()
        require(voices.isNotEmpty()) { "Voice list is empty" }
        require(voices.any { it.id == "jasmine" && it.engine == "jasmine" }) { "Jasmine must stay on the original path" }
        return voices
    }

    private fun loadBundledCatalog(): List<VoiceChoice> {
        val candidates = listOf(
            java.io.File("src/main/assets/voices.txt"),
            java.io.File("app/src/main/assets/voices.txt"),
        )
        val file = candidates.firstOrNull { it.isFile }
        return if (file != null) parse(file.readText()) else parse(FALLBACK)
    }

    // Used only until the app installs assets/voices.txt. The file is the source of truth.
    private const val FALLBACK =
        "jasmine|jasmine.bin|jasmine|0.66|1.0|60|800|true|Mika Jasmine|Default. The original Jasmine voice.\n" +
            "luma|luma.bin|styled|0.83|0.985|60|470|true|Mika Luma Soft|The original Luma Soft voice.\n" +
            "kit|npc_m03.bin|styled|1.0|1.0|0|0|false|Kit|Kit Quickstep\n" +
            "edric|npc_m04.bin|styled|1.0|1.0|0|0|false|Edric|Edric Vale\n"
}
