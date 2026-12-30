package com.livetranslator.app.translate

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class UnigramTokenizerTest {
    @Test
    fun remapUsesPieceTextRatherThanRawIds() {
        val source = File.createTempFile("source", ".json")
        val target = File.createTempFile("target", ".json")
        source.writeText(
            """
            {"model":{"unk_id":1,"vocab":[["</s>",0.0],["<unk>",0.0],["▁hello",-1.0],["▁world",-1.0]]}}
            """.trimIndent(),
        )
        target.writeText(
            """
            {"model":{"unk_id":1,"vocab":[["</s>",0.0],["<unk>",0.0],["▁world",-1.0],["▁hello",-1.0]]}}
            """.trimIndent(),
        )
        val from = UnigramTokenizer.fromTokenizerJson(source)
        val to = UnigramTokenizer.fromTokenizerJson(target)
        val encoded = from.encode("hello world")
        val remapped = from.remap(encoded, to)
        assertArrayEquals(longArrayOf(3, 2, 0), remapped)
        assertEquals("hello world", to.decode(remapped.map { it.toInt() }))
        source.delete()
        target.delete()
    }
}
