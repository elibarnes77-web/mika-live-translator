package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class VoiceImportTest {
    @Test
    fun acceptsAValidBinAndAZipWithManifest() {
        val style = validStyle()
        val bin = VoiceImport.read("captain.bin", style)
        assertEquals("captain", bin.suggestedName)
        assertEquals(1.0f, bin.speed)
        assertEquals(1.0, bin.pitch, 0.0)
        assertEquals(400, bin.pauseMs)

        val sha = VoiceImport.sha256(style)
        val zip = zipOf(
            "voice.bin" to style,
            "manifest.json" to """{"displayName":"Sam","gender":"male","speed":0.94,"pitch":0.928,"pauseMs":340,"sha256":"$sha"}""".toByteArray(),
        )
        val packed = VoiceImport.read("sam-pack.zip", zip)
        assertEquals("Sam", packed.suggestedName)
        assertEquals("male", packed.gender)
        assertEquals(0.94f, packed.speed)
        assertEquals(0.928, packed.pitch, 0.0)
        assertEquals(340, packed.pauseMs)
        assertEquals(sha, packed.sha256)
    }

    @Test
    fun rejectsWrongSizeCorruptAndMismatchedChecksum() {
        assertRejected("wrong.bin", ByteArray(100))
        val broken = validStyle()
        ByteBuffer.wrap(broken).order(ByteOrder.LITTLE_ENDIAN).putFloat(0, Float.NaN)
        assertRejected("nan.bin", broken)
        assertRejected("notes.txt", "hello".toByteArray())
        assertRejected("bad.zip", "not a zip".toByteArray())
        val zip = zipOf(
            "voice.bin" to validStyle(),
            "manifest.json" to """{"displayName":"Nope","sha256":"00"}""".toByteArray(),
        )
        assertRejected("bad-sha.zip", zip)
    }

    @Test
    fun shippedKitStylePassesTheSameChecks() {
        val file = listOf(File("src/main/assets/npc_m03.bin"), File("app/src/main/assets/npc_m03.bin")).first { it.isFile }
        val draft = VoiceImport.read(file.name, file.readBytes())
        assertEquals(VoiceImport.STYLE_BYTES, draft.bytes.size)
        assertTrue(draft.sha256.matches(Regex("[0-9a-f]{64}")))
    }

    private fun assertRejected(name: String, bytes: ByteArray) {
        try {
            VoiceImport.read(name, bytes)
            fail("Expected $name to be rejected")
        } catch (error: VoiceImportException) {
            assertTrue(error.message!!.isNotBlank())
        }
    }

    private fun validStyle(): ByteArray {
        val bytes = ByteArray(VoiceImport.STYLE_BYTES)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        repeat(510 * 256) { buffer.putFloat(0.01f) }
        return bytes
    }

    private fun zipOf(vararg files: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
