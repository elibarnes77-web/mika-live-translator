package com.livetranslator.app.domain

enum class SpeechStream { MEDIA, VOICE_CALL }

data class SpeechRoutePlan(
    val sink: SpeakerSink,
    val useVoiceCommunication: Boolean,
    val selectCommunicationDevice: Boolean,
    val stream: SpeechStream,
)

/**
 * Keep playback usage, audio mode, and the selected device on the same path.
 * Media audio follows A2DP and does not play through a SCO communication device.
 * Voice-communication audio follows the communication device, including the phone speaker.
 */
object SpeechRoute {
    fun plan(sink: SpeakerSink): SpeechRoutePlan = when (sink) {
        SpeakerSink.PHONE -> SpeechRoutePlan(
            sink = sink,
            useVoiceCommunication = true,
            selectCommunicationDevice = true,
            stream = SpeechStream.VOICE_CALL,
        )
        SpeakerSink.BUDS -> SpeechRoutePlan(
            sink = sink,
            useVoiceCommunication = false,
            selectCommunicationDevice = false,
            stream = SpeechStream.MEDIA,
        )
    }
}
