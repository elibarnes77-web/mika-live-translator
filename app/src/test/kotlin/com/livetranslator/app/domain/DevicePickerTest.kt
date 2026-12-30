package com.livetranslator.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePickerTest {
    private val phoneSpeaker = AudioDeviceSnapshot(1, DeviceTypes.BUILTIN_SPEAKER, "")
    private val phoneMic = AudioDeviceSnapshot(2, DeviceTypes.BUILTIN_MIC, "")
    private val budsA2dp = AudioDeviceSnapshot(3, DeviceTypes.BLUETOOTH_A2DP, "AA:BB")
    private val budsSco = AudioDeviceSnapshot(4, DeviceTypes.BLUETOOTH_SCO, "AA:BB")
    private val carSco = AudioDeviceSnapshot(5, DeviceTypes.BLUETOOTH_SCO, "CC:DD")
    private val budsMic = AudioDeviceSnapshot(6, DeviceTypes.BLUETOOTH_SCO, "AA:BB")

    @Test
    fun detectsHeadsetFromOutputsOrCommunicationDevices() {
        assertFalse(DevicePicker.headsetConnected(listOf(phoneSpeaker), emptyList()))
        assertTrue(DevicePicker.headsetConnected(listOf(phoneSpeaker, budsA2dp), emptyList()))
        assertTrue(DevicePicker.headsetConnected(listOf(phoneSpeaker), listOf(budsSco)))
    }

    @Test
    fun prefersTheHeadsetThatIsCurrentlyPlayingMedia() {
        val picked = DevicePicker.pickCommunicationHeadset(
            communication = listOf(carSco, budsSco),
            mediaAddresses = setOf("aa:bb"),
        )
        assertEquals(budsSco, picked)
    }

    @Test
    fun picksMatchingHeadsetMic() {
        val picked = DevicePicker.pickHeadsetMic(listOf(phoneMic, budsMic), budsSco)
        assertEquals(budsMic, picked)
    }

    @Test
    fun picksPhoneSpeakerAndMic() {
        assertEquals(phoneSpeaker, DevicePicker.pickPhoneSpeaker(listOf(budsA2dp, phoneSpeaker)))
        assertEquals(phoneMic, DevicePicker.pickPhoneMic(listOf(budsMic, phoneMic)))
    }
}
