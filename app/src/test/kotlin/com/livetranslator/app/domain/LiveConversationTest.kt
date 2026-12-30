package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveConversationTest {
    @Test
    fun ttsOnsetIsTreatedAsEchoUnlessSpeechIsLoud() {
        assertTrue(EchoDetector.looksLikeEcho(ttsPlaying = true, msSinceTtsStart = 80, rms = 1700f))
        assertFalse(EchoDetector.looksLikeEcho(ttsPlaying = true, msSinceTtsStart = 80, rms = 2800f))
        assertFalse(EchoDetector.looksLikeEcho(ttsPlaying = true, msSinceTtsStart = 500, rms = 1700f))
        assertFalse(EchoDetector.looksLikeEcho(ttsPlaying = false, msSinceTtsStart = 80, rms = 1700f))
    }

    @Test
    fun spokenClausesAreNotRepeatedWhenPartialsGrow() {
        val spoken = SpokenClauses()
        assertEquals(listOf("Hello there."), spoken.takeFresh(listOf("Hello there.")))
        assertEquals(emptyList<String>(), spoken.takeFresh(listOf("Hello there.")))
        assertEquals(listOf("Where is the station?"), spoken.takeFresh(listOf("Hello there.", "Where is the station?")))
    }

    @Test
    fun overlapReplaysTheOtherSpeakerAfterTheFirstTurnEnds() {
        assertTrue(OverlapCatchUp.shouldReplayOther(selectedEnded = true, otherBufferedFrames = 12))
        assertFalse(OverlapCatchUp.shouldReplayOther(selectedEnded = false, otherBufferedFrames = 12))
        assertFalse(OverlapCatchUp.shouldReplayOther(selectedEnded = true, otherBufferedFrames = 2))
    }

    @Test
    fun newerUtteranceDropsOlderPlaybackIncludingCatchUp() {
        val queue = PlaybackQueue()
        queue.enqueue(
            SpeechChunk(1, 0, "old", "es-US", SpeakerSink.PHONE, ConversationTurn.YOU, 1),
        )
        queue.poll()
        queue.enqueue(
            SpeechChunk(1, 1, "catch", "es-US", SpeakerSink.PHONE, ConversationTurn.YOU, 2, catchUp = true),
        )
        val dropped = queue.dropOlderThan(2)
        assertEquals(listOf("old", "catch"), dropped.map { it.text })
        assertEquals(0, queue.pendingCount)
    }
}
