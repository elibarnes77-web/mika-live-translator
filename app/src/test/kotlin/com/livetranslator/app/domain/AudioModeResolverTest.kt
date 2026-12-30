package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioModeResolverTest {
    private val pair = LanguagePair(Languages.english, Languages.spanish)

    @Test
    fun phoneOnlyWhenBudsAreDisconnected() {
        assertEquals(AudioMode.PHONE, AudioModeResolver.effectiveMode(false, AudioMode.AUTO))
        assertEquals(AudioMode.PHONE, AudioModeResolver.effectiveMode(false, AudioMode.BOTH))
        assertEquals(AudioMode.PHONE, AudioModeResolver.effectiveMode(false, AudioMode.BUDS))
    }

    @Test
    fun bothIsDefaultWhenBudsConnect() {
        assertEquals(AudioMode.BOTH, AudioModeResolver.effectiveMode(true, AudioMode.AUTO))
    }

    @Test
    fun chipOverrideWinsWhenBudsAreConnected() {
        assertEquals(AudioMode.BUDS, AudioModeResolver.effectiveMode(true, AudioMode.BUDS))
        assertEquals(AudioMode.PHONE, AudioModeResolver.effectiveMode(true, AudioMode.PHONE))
        assertEquals(AudioMode.BOTH, AudioModeResolver.effectiveMode(true, AudioMode.BOTH))
    }

    @Test
    fun bothModeSendsYourSpeechToTheSpeakerAndTheirSpeechToBuds() {
        val yours = AudioModeResolver.routeFor(AudioMode.BOTH, ConversationTurn.YOU, pair)
        assertEquals(MicSource.BUDS, yours.mic)
        assertEquals(SpeakerSink.PHONE, yours.speaker)
        assertEquals("en", yours.expectedLanguageCode)

        val theirs = AudioModeResolver.routeFor(AudioMode.BOTH, ConversationTurn.THEM, pair)
        assertEquals(MicSource.PHONE, theirs.mic)
        assertEquals(SpeakerSink.BUDS, theirs.speaker)
        assertEquals("es", theirs.expectedLanguageCode)
    }

    @Test
    fun turnsAlternateOnlyInBothMode() {
        assertEquals(ConversationTurn.YOU, AudioModeResolver.startingTurn(AudioMode.BOTH))
        assertEquals(ConversationTurn.THEM, AudioModeResolver.nextTurn(AudioMode.BOTH, ConversationTurn.YOU))
        assertEquals(ConversationTurn.YOU, AudioModeResolver.nextTurn(AudioMode.BOTH, ConversationTurn.THEM))
        assertEquals(ConversationTurn.OPEN, AudioModeResolver.nextTurn(AudioMode.PHONE, ConversationTurn.OPEN))
    }

    @Test
    fun modeChipCyclesThroughAutoBothBudsAndPhone() {
        assertEquals(AudioMode.BOTH, AudioModeResolver.nextOverride(true, AudioMode.AUTO))
        assertEquals(AudioMode.BUDS, AudioModeResolver.nextOverride(true, AudioMode.BOTH))
        assertEquals(AudioMode.PHONE, AudioModeResolver.nextOverride(true, AudioMode.BUDS))
        assertEquals(AudioMode.AUTO, AudioModeResolver.nextOverride(true, AudioMode.PHONE))
        assertEquals(AudioMode.AUTO, AudioModeResolver.nextOverride(false, AudioMode.BOTH))
    }
}
