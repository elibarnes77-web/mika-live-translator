package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueTest {
    private fun chunk(
        utteranceId: Long,
        sequence: Int = 0,
        text: String = "hola",
        catchUp: Boolean = false,
    ) = SpeechChunk(
        utteranceId = utteranceId,
        sequence = sequence,
        text = text,
        languageTag = "es-US",
        sink = SpeakerSink.PHONE,
        speaker = ConversationTurn.YOU,
        createdAtMs = utteranceId,
        catchUp = catchUp,
    )

    @Test
    fun dropsOlderPendingChunksWhenANewerUtteranceArrives() {
        val queue = PlaybackQueue(maxPending = 3)
        queue.enqueue(chunk(1, text = "first"))
        queue.enqueue(chunk(1, sequence = 1, text = "second"))
        val dropped = queue.enqueue(chunk(2, text = "newer"))
        assertEquals(listOf("first", "second"), dropped.map { it.text })
        assertEquals(listOf("newer"), queue.snapshot().map { it.text })
    }

    @Test
    fun neverKeepsMoreThanThePendingLimit() {
        val queue = PlaybackQueue(maxPending = 2)
        queue.enqueue(chunk(1, text = "a"))
        queue.enqueue(chunk(1, sequence = 1, text = "b"))
        val dropped = queue.enqueue(chunk(1, sequence = 2, text = "c"))
        assertEquals(listOf("a"), dropped.map { it.text })
        assertEquals(listOf("b", "c"), queue.snapshot().map { it.text })
    }

    @Test
    fun interruptClearsCurrentAndPendingAndOffersCatchUp() {
        val queue = PlaybackQueue()
        queue.enqueue(chunk(1, text = "Where is the station, please"))
        queue.poll()
        queue.enqueue(chunk(1, sequence = 1, text = "and the tickets"))
        val result = queue.interrupt(nowMs = 50)
        assertEquals("Where is the station, please", result.interrupted?.text)
        assertEquals(listOf("and the tickets"), result.dropped.map { it.text })
        assertTrue(result.catchUp?.catchUp == true)
        assertNull(queue.current)
        assertEquals(0, queue.pendingCount)
    }

    @Test
    fun catchUpIsDroppedIfANewerUtteranceIsAlreadyWaiting() {
        val queue = PlaybackQueue()
        queue.enqueue(chunk(4, text = "latest"))
        val dropped = queue.offerCatchUp(chunk(2, text = "old catch up", catchUp = true))
        assertEquals(listOf("old catch up"), dropped.map { it.text })
        assertEquals(listOf("latest"), queue.snapshot().map { it.text })
    }
}
