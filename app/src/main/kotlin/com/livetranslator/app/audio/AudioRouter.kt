package com.livetranslator.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.livetranslator.app.domain.AudioDeviceSnapshot
import com.livetranslator.app.domain.DevicePicker
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.domain.SpeakerSink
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

    suspend fun prepareSpeaker(sink: SpeakerSink) {
        if (sink == SpeakerSink.PHONE) {
            // Leave call routing so the translation can play out loud even while Buds stay connected.
            audioManager.clearCommunicationDevice()
            audioManager.mode = AudioManager.MODE_NORMAL
            delay(120)
        } else {
            audioManager.mode = AudioManager.MODE_NORMAL
            val headset = DevicePicker.pickCommunicationHeadset(communication(), mediaAddresses())
            if (headset != null) {
                findDevice(headset.id, communicationDevicesRaw())?.let { device ->
                    audioManager.setCommunicationDevice(device)
                    delay(180)
                }
            }
        }
    }

    fun release() {
        runCatching { audioManager.clearCommunicationDevice() }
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
        private const val ROUTE_TIMEOUT_MS = 3000L
        private const val SETTLE_MS = 500L
    }
}
