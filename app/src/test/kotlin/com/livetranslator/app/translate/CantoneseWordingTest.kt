package com.livetranslator.app.translate

import org.junit.Assert.assertTrue
import org.junit.Test

class CantoneseWordingTest {
    @Test
    fun commonMandarinPhrasesBecomeCantonese() {
        val worded = CantoneseWording.apply("火车站在哪里")
        assertTrue(worded.contains("喺邊度"))
        assertTrue(worded.contains("火車") || worded.contains("站"))
    }
}
