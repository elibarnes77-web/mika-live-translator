package com.livetranslator.app.domain

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class ImportedVoiceDraft(
    val bytes: ByteArray,
    val sha256: String,
    val suggestedName: String,
    val gender: String?,
    val speed: Float,
    val pitch: Double,
    val pauseMs: Int,
)

class VoiceImportException(message: String) : Exception(message)

object VoiceImport {
    const val STYLE_BYTES = 510 * 256 * 4
    const val DEFAULT_SPEED = 1.0f
    const val DEFAULT_PITCH = 1.0
    const val DEFAULT_PAUSE_MS = 400
    private const val MAX_ZIP_BYTES = 2_000_000

    fun read(fileName: String, bytes: ByteArray): ImportedVoiceDraft {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".zip") -> readZip(fileName, bytes)
            lower.endsWith(".bin") -> draft(bytes, fileName, manifest = null)
            else -> throw VoiceImportException("Choose a Kokoro .bin voice or a voice pack zip.")
        }
    }

    fun validateStyle(bytes: ByteArray) {
        if (bytes.size != STYLE_BYTES) {
            throw VoiceImportException("That voice file is the wrong size. A Kokoro style file is 522,240 bytes.")
        }
        val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        while (floats.hasRemaining()) {
            if (!floats.get().isFinite()) {
                throw VoiceImportException("That voice file contains invalid numbers.")
            }
        }
    }

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    fun cleanName(raw: String): String {
        val name = raw.trim().replace('|', ' ').replace('\n', ' ').take(40).trim()
        if (name.isEmpty()) throw VoiceImportException("Give the voice a name.")
        return name
    }

    private fun readZip(fileName: String, bytes: ByteArray): ImportedVoiceDraft {
        if (bytes.size > MAX_ZIP_BYTES) {
            throw VoiceImportException("That voice pack is too large.")
        }
        var style: ByteArray? = null
        var manifest: String? = null
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')
                    if (entry.isDirectory) continue
                    if (name.startsWith("/") || name.contains("..")) {
                        throw VoiceImportException("That voice pack is not safe to open.")
                    }
                    val base = name.substringAfterLast('/')
                    val payload = zip.readBytes()
                    if (payload.size > STYLE_BYTES && base.endsWith(".bin", ignoreCase = true)) {
                        throw VoiceImportException("That voice file is the wrong size. A Kokoro style file is 522,240 bytes.")
                    }
                    when {
                        base.equals("manifest.json", ignoreCase = true) -> {
                            if (manifest != null) throw VoiceImportException("That voice pack has more than one manifest.")
                            manifest = payload.toString(Charsets.UTF_8)
                        }
                        base.endsWith(".bin", ignoreCase = true) -> {
                            if (style != null) throw VoiceImportException("That voice pack has more than one voice file.")
                            style = payload
                        }
                    }
                }
            }
        } catch (error: VoiceImportException) {
            throw error
        } catch (_: Exception) {
            throw VoiceImportException("That zip could not be opened.")
        }
        val table = style ?: throw VoiceImportException("That zip does not contain a voice file.")
        return draft(table, fileName, manifest)
    }

    private fun draft(bytes: ByteArray, fileName: String, manifest: String?): ImportedVoiceDraft {
        validateStyle(bytes)
        val digest = sha256(bytes)
        val fields = manifest?.let { parseManifest(it) }.orEmpty()
        val expected = fields["sha256"]?.lowercase()
        if (!expected.isNullOrBlank() && expected != digest) {
            throw VoiceImportException("The checksum does not match this voice file.")
        }
        val speed = fields["speed"]?.toFloatOrNull() ?: DEFAULT_SPEED
        val pitch = fields["pitch"]?.toDoubleOrNull() ?: DEFAULT_PITCH
        val pause = fields["pauseMs"]?.toIntOrNull() ?: DEFAULT_PAUSE_MS
        if (!speed.isFinite() || speed <= 0f || speed > 2f) {
            throw VoiceImportException("That voice pack has an invalid speed.")
        }
        if (!pitch.isFinite() || pitch < 0.5 || pitch > 1.5) {
            throw VoiceImportException("That voice pack has an invalid pitch.")
        }
        if (pause < 0 || pause > 3000) {
            throw VoiceImportException("That voice pack has an invalid pause.")
        }
        val suggested = fields["displayName"]?.trim().orEmpty().ifBlank {
            fileName.substringAfterLast('/').substringBeforeLast('.')
        }
        return ImportedVoiceDraft(
            bytes = bytes,
            sha256 = digest,
            suggestedName = cleanName(suggested.ifBlank { "Imported voice" }),
            gender = fields["gender"]?.trim()?.ifBlank { null },
            speed = speed,
            pitch = pitch,
            pauseMs = pause,
        )
    }

    private fun parseManifest(text: String): Map<String, String> {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw VoiceImportException("That voice pack manifest could not be read.")
        }
        val values = mutableMapOf<String, String>()
        for (key in listOf("displayName", "gender", "speed", "pitch", "pauseMs", "sha256")) {
            val match = Regex("\"$key\"\\s*:\\s*(\"((?:\\\\.|[^\"\\\\])*)\"|-?[0-9]+(?:\\.[0-9]+)?)").find(trimmed) ?: continue
            values[key] = match.groupValues[2].ifBlank { match.groupValues[1] }.replace("\\\"", "\"")
        }
        return values
    }
}
