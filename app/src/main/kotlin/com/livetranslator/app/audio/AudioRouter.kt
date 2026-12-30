package com.livetranslator.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.util.Log
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.livetranslator.app.domain.AudioDeviceSnapshot
import com.livetranslator.app.domain.DevicePicker
import com.livetranslator.app.domain.DeviceTypes
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.domain.SpeakerSink
import com.livetranslator.app.domain.SpeechRoute
import com.livetranslator.app.domain.SpeechStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors

class AudioRouter(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private var deviceCallback: AudioDeviceCallback? = null
    private var focusRequest: AudioFocusRequest? = null

    fun startWatching(onChanged: () -> Unit) {
        stopWatching()
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = onChanged()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = onChanged()
        }
        deviceCallback = callback
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
    }

    fun stopWatching() {
        deviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
        deviceCallback = null
    }

    fun budsConnected(): Boolean = DevicePicker.headsetConnected(outputs(), communication())

    suspend fun prepareMic(source: MicSource): Boolean {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        return if (source == MicSource.BUDS) {
            acquireHeadsetMic()
        } else {
            acquirePhoneMic()
        }
    }

    fun preferredMic(source: MicSource): AudioDeviceInfo? {
        return if (source == MicSource.BUDS) {
            val route = DevicePicker.pickCommunicationHeadset(communication(), mediaAddresses())
            DevicePicker.pickHeadsetMic(inputs(), route)?.let { findDevice(it.id, AudioManager.GET_DEVICES_INPUTS) }
        } else {
            DevicePicker.pickPhoneMic(inputs())?.let { findDevice(it.id, AudioManager.GET_DEVICES_INPUTS) }
        }
    }

    fun preferredSpeaker(sink: SpeakerSink): AudioDeviceInfo? {
        return if (sink == SpeakerSink.BUDS) {
            DevicePicker.pickHeadsetOutput(outputs())?.let { findDevice(it.id, AudioManager.GET_DEVICES_OUTPUTS) }
        } else {
            DevicePicker.pickPhoneSpeaker(outputs())?.let { findDevice(it.id, AudioManager.GET_DEVICES_OUTPUTS) }
        }
    }

    suspend fun prepareSpeaker(sink: SpeakerSink): Boolean {
        val resolved = if (sink == SpeakerSink.BUDS && !budsConnected()) SpeakerSink.PHONE else sink
        val plan = SpeechRoute.plan(resolved)
        if (plan.selectCommunicationDevice) {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            val speaker = audioManager.availableCommunicationDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            }
            if (speaker != null) {
                waitForCommunicationDevice(speaker)
            } else {
                audioManager.clearCommunicationDevice()
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
                delay(ROUTE_SETTLE_MS)
            }
        } else {
            // Media playback must leave SCO. Selecting Buds as the communication
            // device while using USAGE_MEDIA sends audio to a path that stays silent.
            audioManager.clearCommunicationDevice()
            audioManager.mode = AudioManager.MODE_NORMAL
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            waitForMediaHeadset()
        }
        val focused = requestSpeechFocus(resolved)
        Log.i(
            TAG,
            "Playback route sink=$resolved usageVoice=${plan.useVoiceCommunication} " +
                "mode=${audioManager.mode} comm=${audioManager.communicationDevice?.type} focus=$focused",
        )
        return focused
    }

    suspend fun restoreListeningRoute(useBudsMic: Boolean) {
        abandonSpeechFocus()
        if (useBudsMic) prepareMic(MicSource.BUDS) else prepareMic(MicSource.PHONE)
    }

    fun speechAttributes(sink: SpeakerSink): AudioAttributes {
        val plan = SpeechRoute.plan(if (sink == SpeakerSink.BUDS && !budsConnected()) SpeakerSink.PHONE else sink)
        val usage = if (plan.useVoiceCommunication) {
            AudioAttributes.USAGE_VOICE_COMMUNICATION
        } else {
            AudioAttributes.USAGE_MEDIA
        }
        return AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    fun usesVoiceCallVolume(sink: SpeakerSink): Boolean {
        val resolved = if (sink == SpeakerSink.BUDS && !budsConnected()) SpeakerSink.PHONE else sink
        return SpeechRoute.plan(resolved).stream == SpeechStream.VOICE_CALL
    }

    fun requestSpeechFocus(sink: SpeakerSink): Boolean {
        abandonSpeechFocus()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(speechAttributes(sink))
            .setAcceptsDelayedFocusGain(false)
            .build()
        focusRequest = request
        val granted = audioManager.requestAudioFocus(request)
        Log.i(TAG, "Audio focus result=$granted sink=$sink")
        return granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private suspend fun waitForMediaHeadset() {
        val deadline = System.currentTimeMillis() + MEDIA_ROUTE_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            val mediaReady = mediaHeadsetOutputs().isNotEmpty() ||
                outputs().any { DeviceTypes.isHeadsetOutput(it.type) }
            val leftCommunication = audioManager.communicationDevice == null &&
                audioManager.mode == AudioManager.MODE_NORMAL
            if (mediaReady && leftCommunication) {
                delay(ROUTE_SETTLE_MS)
                return
            }
            delay(40)
        }
        Log.w(TAG, "Media headset route did not settle; continuing with current outputs")
        delay(ROUTE_SETTLE_MS)
    }

    private fun mediaHeadsetOutputs(): List<AudioDeviceInfo> {
        val devices = if (Build.VERSION.SDK_INT >= 33) {
            audioManager.getAudioDevicesForAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
        } else {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }
        return devices.filter { device ->
            device.type == DeviceTypes.BLUETOOTH_A2DP ||
                device.type == DeviceTypes.BLE_HEADSET ||
                device.type == DeviceTypes.BLE_SPEAKER ||
                device.type == DeviceTypes.HEARING_AID ||
                device.type == DeviceTypes.BLE_HEARING_AID
        }
    }

    private suspend fun waitForCommunicationDevice(target: AudioDeviceInfo) {
        if (audioManager.communicationDevice?.id == target.id) {
            delay(ROUTE_SETTLE_MS)
            return
        }
        val reported = CompletableDeferred<Unit>()
        val listener = AudioManager.OnCommunicationDeviceChangedListener { device ->
            if (device?.id == target.id) reported.complete(Unit)
        }
        audioManager.addOnCommunicationDeviceChangedListener(executor, listener)
        try {
            if (!audioManager.setCommunicationDevice(target)) {
                Log.w(TAG, "setCommunicationDevice failed for type=${target.type}")
            }
            withTimeoutOrNull(ROUTE_TIMEOUT_MS) { reported.await() }
            delay(ROUTE_SETTLE_MS)
        } finally {
            audioManager.removeOnCommunicationDeviceChangedListener(listener)
        }
    }

    fun abandonSpeechFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    fun release() {
        abandonSpeechFocus()
        runCatching { audioManager.clearCommunicationDevice() }
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = false
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    private suspend fun acquireHeadsetMic(): Boolean {
        val targetSnap = DevicePicker.pickCommunicationHeadset(communication(), mediaAddresses()) ?: return false
        val target = findDevice(targetSnap.id, communicationDevicesRaw()) ?: return false
        if (audioManager.communicationDevice?.id == target.id) {
            delay(SETTLE_MS)
            return true
        }
        val reported = CompletableDeferred<Unit>()
        val listener = AudioManager.OnCommunicationDeviceChangedListener { device ->
            if (device?.id == target.id) reported.complete(Unit)
        }
        audioManager.addOnCommunicationDeviceChangedListener(executor, listener)
        return try {
            if (!audioManager.setCommunicationDevice(target)) return false
            withTimeoutOrNull(ROUTE_TIMEOUT_MS) { reported.await() } ?: return false
            delay(SETTLE_MS)
            true
        } finally {
            audioManager.removeOnCommunicationDeviceChangedListener(listener)
        }
    }

    private suspend fun acquirePhoneMic(): Boolean {
        val phone = audioManager.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC || it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        }
        if (phone != null) {
            audioManager.setCommunicationDevice(phone)
        } else {
            audioManager.clearCommunicationDevice()
        }
        delay(80)
        return true
    }

    private fun outputs(): List<AudioDeviceSnapshot> =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.snapshot() }

    private fun inputs(): List<AudioDeviceSnapshot> =
        audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).map { it.snapshot() }

    private fun communication(): List<AudioDeviceSnapshot> =
        audioManager.availableCommunicationDevices.map { it.snapshot() }

    private fun communicationDevicesRaw(): Int = AudioManager.GET_DEVICES_OUTPUTS

    private fun mediaAddresses(): Set<String> {
        if (Build.VERSION.SDK_INT < 33) return emptySet()
        return audioManager.getAudioDevicesForAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build(),
        ).mapNotNull { it.address.uppercase() }.toSet()
    }

    private fun findDevice(id: Int, flags: Int): AudioDeviceInfo? =
        audioManager.getDevices(flags).firstOrNull { it.id == id }
            ?: audioManager.availableCommunicationDevices.firstOrNull { it.id == id }

    private fun AudioDeviceInfo.snapshot() = AudioDeviceSnapshot(
        id = id,
        type = type,
        address = address.orEmpty(),
        productName = productName?.toString().orEmpty(),
    )

    companion object {
        private const val TAG = "LiveTranslator"
        private const val ROUTE_TIMEOUT_MS = 3000L
        private const val SETTLE_MS = 500L
        private const val ROUTE_SETTLE_MS = 350L
        private const val MEDIA_ROUTE_TIMEOUT_MS = 900L
    }
}
