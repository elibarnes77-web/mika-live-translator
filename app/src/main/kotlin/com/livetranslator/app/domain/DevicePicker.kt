package com.livetranslator.app.domain

data class AudioDeviceSnapshot(
    val id: Int,
    val type: Int,
    val address: String,
    val productName: String = "",
)

object DeviceTypes {
    const val BUILTIN_SPEAKER = 2
    const val BUILTIN_MIC = 15
    const val BLUETOOTH_SCO = 7
    const val BLUETOOTH_A2DP = 8
    const val BLE_HEADSET = 26
    const val BLE_SPEAKER = 27
    const val HEARING_AID = 23
    const val BLE_HEARING_AID = 33

    fun isHeadsetCommunication(type: Int): Boolean =
        type == BLUETOOTH_SCO || type == BLE_HEADSET || type == BLE_HEARING_AID || type == HEARING_AID

    fun isHeadsetOutput(type: Int): Boolean =
        isHeadsetCommunication(type) || type == BLUETOOTH_A2DP || type == BLE_SPEAKER
}

object DevicePicker {
    fun headsetConnected(
        outputs: List<AudioDeviceSnapshot>,
        communication: List<AudioDeviceSnapshot>,
    ): Boolean =
        outputs.any { DeviceTypes.isHeadsetOutput(it.type) } ||
            communication.any { DeviceTypes.isHeadsetCommunication(it.type) }

    fun pickCommunicationHeadset(
        communication: List<AudioDeviceSnapshot>,
        mediaAddresses: Set<String> = emptySet(),
    ): AudioDeviceSnapshot? {
        val headsets = communication.filter { DeviceTypes.isHeadsetCommunication(it.type) }
        if (headsets.isEmpty()) return null
        val media = mediaAddresses.map { it.uppercase() }.toSet()
        return headsets.firstOrNull { it.address.uppercase() in media }
            ?: headsets.firstOrNull { it.type == DeviceTypes.BLE_HEADSET || it.type == DeviceTypes.BLE_HEARING_AID }
            ?: headsets.firstOrNull { it.type == DeviceTypes.BLUETOOTH_SCO }
            ?: headsets.first()
    }

    fun pickHeadsetOutput(outputs: List<AudioDeviceSnapshot>): AudioDeviceSnapshot? {
        val headsets = outputs.filter { DeviceTypes.isHeadsetOutput(it.type) }
        return headsets.firstOrNull { it.type == DeviceTypes.BLE_HEADSET }
            ?: headsets.firstOrNull { it.type == DeviceTypes.BLUETOOTH_A2DP }
            ?: headsets.firstOrNull { it.type == DeviceTypes.BLUETOOTH_SCO }
            ?: headsets.firstOrNull()
    }

    fun pickPhoneSpeaker(outputs: List<AudioDeviceSnapshot>): AudioDeviceSnapshot? =
        outputs.firstOrNull { it.type == DeviceTypes.BUILTIN_SPEAKER }

    fun pickPhoneMic(inputs: List<AudioDeviceSnapshot>): AudioDeviceSnapshot? =
        inputs.firstOrNull { it.type == DeviceTypes.BUILTIN_MIC }

    fun pickHeadsetMic(
        inputs: List<AudioDeviceSnapshot>,
        route: AudioDeviceSnapshot?,
    ): AudioDeviceSnapshot? {
        val headsetInputs = inputs.filter { DeviceTypes.isHeadsetCommunication(it.type) }
        if (headsetInputs.isEmpty()) return null
        if (route != null) {
            headsetInputs.firstOrNull { it.address.equals(route.address, ignoreCase = true) }?.let { return it }
            val routeIsLe = route.type == DeviceTypes.BLE_HEADSET || route.type == DeviceTypes.BLE_HEARING_AID
            headsetInputs.firstOrNull {
                val inputIsLe = it.type == DeviceTypes.BLE_HEADSET || it.type == DeviceTypes.BLE_HEARING_AID
                inputIsLe == routeIsLe
            }?.let { return it }
        }
        return headsetInputs.first()
    }
}
