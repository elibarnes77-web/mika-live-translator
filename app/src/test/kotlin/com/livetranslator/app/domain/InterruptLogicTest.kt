package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterruptLogicTest {
    @Test
    fun bargeInStopsTtsWhenSpeechStarts() {
        val action = InterruptLogic.onVad(VadEvent.SPEECH_START, ttsPlaying = true, looksLikeEcho = false)
        assertEquals(InterruptAction.STOP_AND_LISTEN, action)
    }

    @Test
    fun ignoresVadThatLooksLikeTheAppsOwnTts() {
        val action = InterruptLogic.onVad(VadEvent.SPEECH_START, ttsPlaying = true, looksLikeEcho = true)
        assertEquals(InterruptAction.NONE, action)
    }

    @Test
    fun dropsTranscriptsThatMatchRecentTts() {
        assertTrue(
            InterruptLogic.shouldDropTranscript(
                heard = "donde esta la estacion",
                recentlySpoken = listOf("¿Dónde está la estación?"),
                ttsPlaying = false,
                bargeInActive = false,
            ),
        )
    }

    @Test
    fun dropsRecognizerOutputWhileTtsIsPlayingUnlessBargedIn() {
        assertTrue(
            InterruptLogic.shouldDropTranscript(
                heard = "wait a second",
                recentlySpoken = emptyList(),
                ttsPlaying = true,
                bargeInActive = false,
            ),
        )
        assertFalse(
            InterruptLogic.shouldDropTranscript(
                heard = "wait a second",
                recentlySpoken = emptyList(),
                ttsPlaying = true,
                bargeInActive = true,
            ),
        )
    }
}
