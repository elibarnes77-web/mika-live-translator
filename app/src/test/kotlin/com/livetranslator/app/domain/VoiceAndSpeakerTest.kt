package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAndSpeakerTest {
    @Test
    fun vadRequiresSustainedEnergyBeforeSpeechStart() {
        val vad = VoiceActivityDetector(startHoldMs = 80, startThreshold = 900f)
        assertEquals(VadEvent.NONE, vad.accept(VadSample(1200f, 0), ttsPlaying = false))
        assertEquals(VadEvent.SPEECH_START, vad.accept(VadSample(1200f, 90), ttsPlaying = false))
        assertTrue(vad.isSpeaking)
    }

    @Test
    fun ttsPlaybackRaisesTheBargeInThreshold() {
        val vad = VoiceActivityDetector(startThreshold = 900f, bargeInThreshold = 1600f, startHoldMs = 0)
        assertEquals(VadEvent.NONE, vad.accept(VadSample(1200f, 0), ttsPlaying = true))
        assertEquals(VadEvent.SPEECH_START, vad.accept(VadSample(1800f, 10), ttsPlaying = true))
    }

    @Test
    fun newestSpeakerWinsDuringARecentBargeIn() {
        val picked = SpeakerPriority.pick(
            candidates = listOf(
                MicEnergy(MicSource.BUDS, rms = 2000f, speaking = true, onsetMs = 100),
                MicEnergy(MicSource.PHONE, rms = 1500f, speaking = true, onsetMs = 800),
            ),
            current = MicSource.BUDS,
            nowMs = 900,
        )
        assertEquals(MicSource.PHONE, picked)
    }

    @Test
    fun louderSpeakerWinsAfterTheBargeInWindow() {
        val picked = SpeakerPriority.pick(
            candidates = listOf(
                MicEnergy(MicSource.BUDS, rms = 3000f, speaking = true, onsetMs = 100),
                MicEnergy(MicSource.PHONE, rms = 1200f, speaking = true, onsetMs = 200),
            ),
            current = MicSource.PHONE,
            nowMs = 2000,
        )
        assertEquals(MicSource.BUDS, picked)
    }

    @Test
    fun echoGuardMatchesTranslatedPlayback() {
        assertTrue(EchoGuard.looksLikeSelfSpeech("donde esta la estacion", listOf("Dónde está la estación")))
        assertFalse(EchoGuard.looksLikeSelfSpeech("wait a second", listOf("Dónde está la estación")))
    }

    @Test
    fun bothModeRoutesByDetectedLanguage() {
        val pair = LanguagePair(Languages.english, Languages.spanish)
        assertEquals(SpeakerSink.PHONE, AudioModeResolver.liveSpeaker(AudioMode.BOTH, pair, "en"))
        assertEquals(SpeakerSink.BUDS, AudioModeResolver.liveSpeaker(AudioMode.BOTH, pair, "es"))
        assertEquals(SpeakerSink.BUDS, AudioModeResolver.liveSpeaker(AudioMode.BOTH, pair, "fr"))
        assertEquals(listOf(MicSource.BUDS, MicSource.PHONE), AudioModeResolver.liveMics(AudioMode.BOTH))
    }
}
