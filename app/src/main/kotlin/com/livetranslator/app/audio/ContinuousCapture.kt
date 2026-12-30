package com.livetranslator.app.audio

import android.annotation.SuppressLint
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import com.livetranslator.app.domain.MicEnergy
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.domain.OverlapCatchUp
import com.livetranslator.app.domain.SpeakerPriority
import com.livetranslator.app.domain.VadEvent
import com.livetranslator.app.domain.VadSample
import com.livetranslator.app.domain.VoiceActivityDetector
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

class ContinuousCapture {
    private val running = AtomicBoolean(false)
    private val streams = mutableListOf<MicStream>()
    private var thread: Thread? = null
    private var sink: OutputStream? = null
    private var selected: MicSource? = null
    private val vadByMic = mutableMapOf<MicSource, VoiceActivityDetector>()

    @Volatile var ttsPlaying: Boolean = false
    @Volatile var bargeInActive: Boolean = false

    var onVad: ((MicSource, VadEvent, Float) -> Unit)? = null
    var onLevel: ((Float) -> Unit)? = null
    var onUtterance: ((ShortArray) -> Unit)? = null
    private val utterance = ArrayList<Short>(SAMPLE_RATE * 4)
    private var capturingUtterance = false

    @SuppressLint("MissingPermission")
    fun start(mics: List<Pair<MicSource, AudioDeviceInfo?>>): Boolean {
        stop()
        val opened = mics.mapNotNull { (source, device) -> openStream(source, device) }
        if (opened.isEmpty()) return false
        streams += opened
        opened.forEach { vadByMic[it.source] = VoiceActivityDetector() }
        running.set(true)
        thread = Thread({ loop() }, "lt-capture").also { it.start() }
        return true
    }

    fun attachSink(output: OutputStream?) {
        sink = output
        if (output != null) {
            val chosen = selected?.let { source -> streams.firstOrNull { it.source == source } }
                ?: streams.firstOrNull()
            chosen?.let { stream ->
                synchronized(stream.preRoll) {
                    stream.preRoll.forEach { chunk -> runCatching { output.write(chunk) } }
                }
            }
        }
    }

    fun flushBargeInAudio() {
        val chosen = selected?.let { source -> streams.firstOrNull { it.source == source } }
            ?: streams.firstOrNull()
            ?: return
        flushPreRoll(chosen)
    }

    fun isHealthy(): Boolean =
        running.get() && streams.isNotEmpty() && streams.all {
            it.record.recordingState == AudioRecord.RECORDSTATE_RECORDING
        }

    fun stop() {
        running.set(false)
        thread?.join(400)
        thread = null
        streams.forEach { it.release() }
        streams.clear()
        vadByMic.clear()
        sink = null
        selected = null
        bargeInActive = false
        capturingUtterance = false
        utterance.clear()
    }

    private fun beginUtterance(stream: MicStream) {
        utterance.clear()
        capturingUtterance = true
        synchronized(stream.preRoll) {
            stream.preRoll.forEach { chunk -> appendBytes(chunk) }
        }
    }

    private fun appendUtterance(frame: ShortArray) {
        if (utterance.size > SAMPLE_RATE * 12) return
        frame.forEach { utterance.add(it) }
    }

    private fun appendBytes(bytes: ByteArray) {
        var i = 0
        while (i + 1 < bytes.size) {
            val sample = (bytes[i].toInt() and 0xFF) or (bytes[i + 1].toInt() shl 8)
            utterance.add(sample.toShort())
            i += 2
        }
    }

    private fun finishUtterance() {
        if (!capturingUtterance) return
        capturingUtterance = false
        if (utterance.isEmpty()) return
        val pcm = ShortArray(utterance.size) { utterance[it] }
        utterance.clear()
        onUtterance?.invoke(pcm)
    }

    private fun loop() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        val buffers = streams.associateWith { ShortArray(FRAME_SAMPLES) }
        while (running.get()) {
            val now = System.currentTimeMillis()
            val energies = mutableListOf<MicEnergy>()
            val frames = mutableMapOf<MicSource, ShortArray>()
            val events = mutableMapOf<MicSource, VadEvent>()
            for (stream in streams) {
                val buf = buffers.getValue(stream)
                val read = stream.record.read(buf, 0, buf.size)
                if (read <= 0) continue
                val frame = if (read == buf.size) buf.copyOf() else buf.copyOf(read)
                frames[stream.source] = frame
                val rms = rms(frame)
                val vad = vadByMic.getValue(stream.source)
                val event = vad.accept(VadSample(rms, now), ttsPlaying && !bargeInActive)
                events[stream.source] = event
                if (event != VadEvent.NONE) {
                    onVad?.invoke(stream.source, event, rms)
                }
                if (event == VadEvent.SPEECH_START) {
                    stream.onsetMs = now
                    if (stream.source == (selected ?: stream.source)) beginUtterance(stream)
                }
                energies += MicEnergy(stream.source, rms, vad.isSpeaking, stream.onsetMs)
                remember(stream, toBytes(frame))
            }
            val previous = selected
            selected = SpeakerPriority.pick(energies, selected, now) ?: streams.firstOrNull()?.source
            onLevel?.invoke(energies.maxOfOrNull { it.rms } ?: 0f)
            val chosenSource = selected ?: continue
            val chosenStream = streams.firstOrNull { it.source == chosenSource } ?: continue
            if (previous != null && previous != chosenSource) {
                flushPreRoll(chosenStream)
            }
            val chosen = frames[chosenSource] ?: continue
            val bytes = toBytes(chosen)
            for (stream in streams) {
                if (stream.source != chosenSource && vadByMic[stream.source]?.isSpeaking == true) {
                    frames[stream.source]?.let { holdOverlap(stream, toBytes(it)) }
                }
            }
            val allowWrite = !ttsPlaying || bargeInActive || vadByMic[chosenSource]?.isSpeaking == true
            if (allowWrite) {
                runCatching { sink?.write(bytes) }
            }
            if (capturingUtterance && allowWrite) appendUtterance(chosen)
            if (events[chosenSource] == VadEvent.SPEECH_END) finishUtterance()
            val selectedEnded = events[chosenSource] == VadEvent.SPEECH_END
            val other = streams.firstOrNull { it.source != chosenSource }
            if (other != null && OverlapCatchUp.shouldReplayOther(selectedEnded, other.overlap.size)) {
                selected = other.source
                flushOverlap(other)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun openStream(source: MicSource, device: AudioDeviceInfo?): MicStream? {
        return try {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf * 4, SAMPLE_RATE * 2))
                .build()
            if (device != null) record.preferredDevice = device
            val aec = if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(record.audioSessionId)?.also { it.enabled = true }
            } else null
            val ns = if (NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(record.audioSessionId)?.also { it.enabled = true }
            } else null
            record.startRecording()
            MicStream(source, record, aec, ns)
        } catch (_: Exception) {
            null
        }
    }

    private fun remember(stream: MicStream, bytes: ByteArray) {
        synchronized(stream.preRoll) {
            stream.preRoll.addLast(bytes)
            while (stream.preRoll.size > PRE_ROLL_FRAMES) stream.preRoll.removeFirst()
        }
    }

    private fun holdOverlap(stream: MicStream, bytes: ByteArray) {
        synchronized(stream.overlap) {
            stream.overlap.addLast(bytes)
            while (stream.overlap.size > OVERLAP_FRAMES) stream.overlap.removeFirst()
        }
    }

    private fun flushPreRoll(stream: MicStream) {
        val output = sink ?: return
        synchronized(stream.preRoll) {
            stream.preRoll.forEach { chunk -> runCatching { output.write(chunk) } }
        }
    }

    private fun flushOverlap(stream: MicStream) {
        val output = sink ?: return
        synchronized(stream.overlap) {
            stream.overlap.forEach { chunk -> runCatching { output.write(chunk) } }
            stream.overlap.clear()
        }
    }

    private fun rms(frame: ShortArray): Float {
        if (frame.isEmpty()) return 0f
        var sum = 0.0
        for (sample in frame) sum += sample.toDouble() * sample.toDouble()
        return sqrt(sum / frame.size).toFloat()
    }

    private fun toBytes(frame: ShortArray): ByteArray {
        val out = ByteArray(frame.size * 2)
        var i = 0
        for (sample in frame) {
            out[i++] = (sample.toInt() and 0xFF).toByte()
            out[i++] = (sample.toInt() shr 8).toByte()
        }
        return out
    }

    private class MicStream(
        val source: MicSource,
        val record: AudioRecord,
        val aec: AcousticEchoCanceler?,
        val ns: NoiseSuppressor?,
    ) {
        var onsetMs: Long = 0L
        val preRoll = ArrayDeque<ByteArray>()
        val overlap = ArrayDeque<ByteArray>()
        fun release() {
            runCatching { record.stop() }
            runCatching { record.release() }
            runCatching { aec?.release() }
            runCatching { ns?.release() }
        }
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val FRAME_SAMPLES = 320
        private const val PRE_ROLL_FRAMES = 15
        private const val OVERLAP_FRAMES = 100
    }
}
