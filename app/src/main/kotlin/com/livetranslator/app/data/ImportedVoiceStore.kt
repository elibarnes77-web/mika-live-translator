package com.livetranslator.app.data

import android.content.Context
import com.livetranslator.app.domain.ImportedVoiceDraft
import com.livetranslator.app.domain.VoiceChoice
import com.livetranslator.app.domain.VoiceImport
import com.livetranslator.app.domain.Voices
import java.io.File

class ImportedVoiceStore(context: Context) {
    private val root = File(context.applicationContext.noBackupFilesDir, "imported-voices")

    fun directory(): File = root

    fun load(): List<VoiceChoice> {
        val catalog = File(root, "voices.txt")
        if (!catalog.isFile) return emptyList()
        return catalog.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                runCatching { Voices.parse("jasmine|jasmine.bin|jasmine|0.66|1.0|60|800|true|Mika Jasmine|Default\n$line").last() }.getOrNull()
            }
            .filter { it.id.startsWith("import-") && File(root, it.file).isFile }
    }

    fun installIntoVoices() {
        Voices.installImported(load())
    }

    fun save(draft: ImportedVoiceDraft, name: String): VoiceChoice {
        root.mkdirs()
        val label = VoiceImport.cleanName(name)
        val id = uniqueId(draft.sha256)
        val file = "$id.bin"
        File(root, file).writeBytes(draft.bytes)
        val detail = draft.gender?.let { "Imported voice, $it" } ?: "Imported voice"
        val choice = VoiceChoice(
            id = id,
            label = label,
            detail = detail,
            file = file,
            engine = "styled",
            speed = draft.speed,
            ratio = draft.pitch,
            clauseMs = 60,
            sentenceMs = draft.pauseMs,
            lengthen = false,
        )
        write(load().filterNot { it.id == id } + choice)
        Voices.installImported(load())
        return choice
    }

    fun rename(id: String, name: String) {
        val label = VoiceImport.cleanName(name)
        write(load().map { if (it.id == id) it.copy(label = label) else it })
        Voices.installImported(load())
    }

    fun delete(id: String) {
        val current = load()
        val target = current.firstOrNull { it.id == id } ?: return
        File(root, target.file).delete()
        write(current.filterNot { it.id == id })
        Voices.installImported(load())
    }

    private fun uniqueId(sha: String): String {
        val base = "import-" + sha.take(12)
        val used = load().map { it.id }.toSet()
        if (base !in used) return base
        var index = 2
        while ("$base-$index" in used) index++
        return "$base-$index"
    }

    private fun write(voices: List<VoiceChoice>) {
        root.mkdirs()
        val text = buildString {
            append("# Imported voices. These stay in no-backup storage across updates.\n")
            voices.forEach { voice ->
                append(
                    listOf(
                        voice.id,
                        voice.file,
                        voice.engine,
                        voice.speed.toString(),
                        voice.ratio.toString(),
                        voice.clauseMs.toString(),
                        voice.sentenceMs.toString(),
                        voice.lengthen.toString(),
                        voice.label,
                        voice.detail,
                    ).joinToString("|"),
                )
                append('\n')
            }
        }
        File(root, "voices.txt").writeText(text)
    }
}
