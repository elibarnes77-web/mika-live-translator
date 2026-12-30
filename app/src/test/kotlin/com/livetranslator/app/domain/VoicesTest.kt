package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VoicesTest {
    @Test
    fun catalogKeepsJasmineAndLumaSettingsAndMaleSlots() {
        val file = listOf(File("src/main/assets/voices.txt"), File("app/src/main/assets/voices.txt")).first { it.isFile }
        val voices = Voices.parse(file.readText())
        assertEquals(listOf("jasmine", "luma", "kit", "edric"), voices.map { it.id })
        val jasmine = voices.first { it.id == "jasmine" }
        assertEquals("jasmine", jasmine.engine)
        assertEquals(0.66f, jasmine.speed)
        assertEquals(1.0, jasmine.ratio, 0.0)
        assertEquals(800, jasmine.sentenceMs)
        val luma = voices.first { it.id == "luma" }
        assertEquals(0.83f, luma.speed)
        assertEquals(0.985, luma.ratio, 0.0)
        assertEquals(470, luma.sentenceMs)
        assertEquals("npc_m03.bin", voices.first { it.id == "kit" }.file)
        assertEquals("npc_m04.bin", voices.first { it.id == "edric" }.file)
        assertEquals(1.0f, voices.first { it.id == "kit" }.speed)
        assertEquals(1.0f, voices.first { it.id == "edric" }.speed)
        assertEquals("Kit", voices.first { it.id == "kit" }.label)
        assertEquals("Edric", voices.first { it.id == "edric" }.label)
        assertTrue(voices.none { it.id == "perrin" || it.file == "npc_m09.bin" })
    }

    @Test
    fun aNewVoiceIsOneSettingsLine() {
        val catalog = File("src/main/assets/voices.txt").takeIf { it.isFile }?.readText()
            ?: File("app/src/main/assets/voices.txt").readText()
        val extra = Voices.parse(catalog + "sam|sam.bin|styled|1.0|1.0|0|0|false|Sam|Sam\n")
        assertTrue(extra.any { it.id == "sam" && it.file == "sam.bin" })
    }
}
