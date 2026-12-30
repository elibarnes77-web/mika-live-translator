package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechRouteTest {
    @Test
    fun phoneSpeakerUsesVoiceCommunicationAndSelectsADevice() {
        val plan = SpeechRoute.plan(SpeakerSink.PHONE)
        assertTrue(plan.useVoiceCommunication)
        assertTrue(plan.selectCommunicationDevice)
        assertEquals(SpeechStream.VOICE_CALL, plan.stream)
    }

    @Test
    fun budsPlaybackUsesMediaAndDoesNotSelectACommunicationDevice() {
        val plan = SpeechRoute.plan(SpeakerSink.BUDS)
        assertFalse(plan.useVoiceCommunication)
        assertFalse(plan.selectCommunicationDevice)
        assertEquals(SpeechStream.MEDIA, plan.stream)
    }
}
