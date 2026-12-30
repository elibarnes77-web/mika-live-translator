package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClauseSplitterTest {
    @Test
    fun splitsOnPunctuationIntoShortClauses() {
        val clauses = ClauseSplitter.split("Hello there. Where is the station?")
        assertEquals(listOf("Hello there.", "Where is the station?"), clauses)
    }

    @Test
    fun holdsAnUnfinishedPartialUntilAClauseBoundary() {
        val (ready, rest) = ClauseSplitter.completedClauses("Where is the", isFinal = false)
        assertTrue(ready.isEmpty())
        assertEquals("Where is the", rest)
    }

    @Test
    fun emitsCompletedPartialClausesAndKeepsTheTail() {
        val (ready, rest) = ClauseSplitter.completedClauses("Hello there. Where is", isFinal = false)
        assertEquals(listOf("Hello there."), ready)
        assertEquals("Where is", rest)
    }

    @Test
    fun finalUtteranceFlushesTheRemainder() {
        val (ready, rest) = ClauseSplitter.completedClauses("Hello there. Where is", isFinal = true)
        assertEquals(listOf("Hello there.", "Where is"), ready)
        assertEquals("", rest)
    }
}
