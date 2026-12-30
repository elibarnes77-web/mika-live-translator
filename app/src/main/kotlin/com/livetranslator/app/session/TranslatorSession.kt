package com.livetranslator.app.session

import android.content.Context
import android.util.Log
import com.livetranslator.app.audio.AudioRouter
import com.livetranslator.app.data.PreferencesStore
import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.AudioModeResolver
import com.livetranslator.app.domain.ClauseSplitter
import com.livetranslator.app.domain.ConversationLogic
import com.livetranslator.app.domain.ConversationTurn
import com.livetranslator.app.domain.InterruptLogic
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.domain.PlaybackQueue
import com.livetranslator.app.domain.SpeakerSink
import com.livetranslator.app.domain.SpeechChunk
import com.livetranslator.app.domain.VadEvent
import com.livetranslator.app.speech.SpeechEngine
import com.livetranslator.app.speech.SpeechResult
import com.livetranslator.app.translate.OnDeviceTranslator
import com.livetranslator.app.tts.SpeechPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class TranslatorSession(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val prefs = PreferencesStore(appContext)
    private val router = AudioRouter(appContext)
    private val speech = SpeechEngine(appContext)
    private val translator = OnDeviceTranslator()
    private val player = SpeechPlayer(appContext)
    private val queue = PlaybackQueue()
    private val events = Channel<SpeechResult>(Channel.BUFFERED)
    private val utteranceIds = AtomicLong(1)

    private val _state = MutableStateFlow(
        TranslatorUiState(
            pair = prefs.loadPair(),
            modeOverride = prefs.loadModeOverride(),
        ),
    )
    val state: StateFlow<TranslatorUiState> = _state

    private var loopJob: Job? = null
    private var playbackJob: Job? = null
    private var currentUtterance = 0L
    private var spokenPrefix = ""
    private val recentTts = ArrayDeque<String>()
    private var bargeIn = false

    init {
        refreshDevices()
        router.startWatching { refreshDevices() }
    }

    fun refreshDevices() {
        val buds = router.budsConnected()
        _state.update { current ->
            val override = if (!buds && current.modeOverride != AudioMode.AUTO) AudioMode.AUTO else current.modeOverride
            current.copy(
                budsConnected = buds,
                modeOverride = override,
                effectiveMode = AudioModeResolver.effectiveMode(buds, override),
            )
        }
    }

    fun setPair(pair: LanguagePair) {
        prefs.savePair(pair)
        _state.update { it.copy(pair = pair) }
    }

    fun swapLanguages() = setPair(_state.value.pair.swapped())

    fun showUiError(message: String) {
        _state.update { it.copy(error = message, status = message, phase = SessionPhase.ERROR) }
    }

    fun clearUiError() {
        _state.update {
            if (it.running) it.copy(error = null) else it.copy(error = null, phase = SessionPhase.IDLE, status = "Tap Start and just talk")
        }
    }

    fun cycleMode() {
        val next = AudioModeResolver.nextOverride(_state.value.budsConnected, _state.value.modeOverride)
        prefs.saveModeOverride(next)
        _state.update {
            it.copy(
                modeOverride = next,
                effectiveMode = AudioModeResolver.effectiveMode(it.budsConnected, next),
            )
        }
    }

    fun start() {
        if (loopJob?.isActive == true) return
        if (!speech.isAvailable()) {
            fail("Speech recognition is not available on this phone.")
            return
        }
        _state.update {
            it.copy(running = true, phase = SessionPhase.PREPARING, status = "Getting ready…", error = null)
        }
        loopJob = scope.launch { runLoop() }
    }

    fun stop() {
        loopJob?.cancel()
        playbackJob?.cancel()
        loopJob = null
        playbackJob = null
        speech.stop()
        player.stop()
        router.release()
        queue.clear()
        _state.update {
            it.copy(
                running = false,
                phase = SessionPhase.IDLE,
                turn = ConversationTurn.OPEN,
                liveTranscript = "",
                interrupted = false,
                voiceLevel = 0f,
                status = "Tap Start and just talk",
                error = null,
            )
        }
    }

    fun release() {
        stop()
        router.stopWatching()
        speech.destroy()
        player.shutdown()
        translator.close()
    }

    suspend fun testVoice(): String {
        return try {
            player.prepare()
            val locale = Locale.forLanguageTag(_state.value.pair.theirs.speechTag)
            val focused = router.prepareSpeaker(SpeakerSink.PHONE)
            val result = player.speak(
                text = "Live Translator is ready.",
                locale = locale,
                attributes = router.speechAttributes(SpeakerSink.PHONE),
                voiceCallVolume = router.usesVoiceCallVolume(SpeakerSink.PHONE),
            )
            val message = when {
                result.spoken -> result.message ?: "Voice is working."
                !focused -> result.message ?: "Could not get audio focus to play the test voice."
                else -> result.message ?: "Could not play the test voice."
            }
            _state.update {
                it.copy(
                    needsVoiceInstall = result.needsVoiceInstall,
                    voiceMessage = message,
                    status = if (result.spoken) "Test voice played" else message,
                    error = if (result.spoken) null else message,
                )
            }
            message
        } catch (error: Exception) {
            Log.e(TAG, "Test voice failed", error)
            val message = error.message ?: "Could not play the test voice."
            _state.update { it.copy(status = message, error = message, voiceMessage = message) }
            message
        } finally {
            if (_state.value.running) {
                router.restoreListeningRoute(_state.value.effectiveMode != AudioMode.PHONE)
            } else {
                router.release()
            }
        }
    }

    fun voiceInstallIntent() = player.installVoiceIntent()

    private suspend fun runLoop() {
        try {
            player.prepare()
            translator.ensureModels(_state.value.pair) { status ->
                _state.update { it.copy(status = status, phase = SessionPhase.PREPARING) }
            }
        } catch (error: Exception) {
            fail(friendlyError(error, "Need internet once to download language packs."))
            return
        }

        val snapshot = _state.value
        val mics = AudioModeResolver.liveMics(snapshot.effectiveMode).map { source ->
            source to router.preferredMic(source)
        }
        if (mics.any { it.first == MicSource.BUDS }) {
            router.prepareMic(MicSource.BUDS)
        } else {
            router.prepareMic(MicSource.PHONE)
        }
        speech.onPartial = { events.trySend(it) }
        speech.onFinal = { events.trySend(it) }
        speech.onVad = { _, event, rms -> onVad(event, rms) }
        speech.onLevel = { rms ->
            val level = (rms / 3500f).coerceIn(0f, 1f)
            _state.update { current ->
                if (!current.running) current else current.copy(voiceLevel = level)
            }
        }
        if (!speech.start(
                mics = mics,
                languageTag = null,
                allowedTags = listOf(snapshot.pair.mine.speechTag, snapshot.pair.theirs.speechTag),
            )
        ) {
            fail("Could not start the microphone.")
            return
        }
        playbackJob = scope.launch { playbackLoop() }
        _state.update { it.copy(phase = SessionPhase.LISTENING, status = "Listening — just talk") }

        for (event in events) {
            if (!_state.value.running) break
            handleSpeech(event)
        }
    }

    private fun onVad(event: VadEvent, rms: Float) {
        val level = (rms / 3500f).coerceIn(0f, 1f)
        _state.update { it.copy(voiceLevel = if (event == VadEvent.SPEECH_END) 0f else level) }
        val action = InterruptLogic.onVad(event, player.isPlaying, looksLikeEcho = false)
        when (action) {
            com.livetranslator.app.domain.InterruptAction.DUCK -> player.duck()
            com.livetranslator.app.domain.InterruptAction.STOP_AND_LISTEN -> {
                bargeIn = true
                speech.markBargeIn()
                player.stop()
                val result = queue.interrupt(System.currentTimeMillis())
                queue.offerCatchUp(result.catchUp)
                _state.update {
                    it.copy(
                        interrupted = true,
                        phase = SessionPhase.LISTENING,
                        status = "Interrupted — listening",
                    )
                }
            }
            else -> Unit
        }
    }

    private suspend fun handleSpeech(result: SpeechResult) {
        if (InterruptLogic.shouldDropTranscript(result.text, recentTts.toList(), player.isPlaying, bargeIn)) {
            if (result.isFinal) bargeIn = false
            return
        }
        if (result.isFinal) bargeIn = false
        if (currentUtterance == 0L || result.isFinal.not() && spokenPrefix.isEmpty() && _state.value.liveTranscript.isEmpty()) {
            currentUtterance = utteranceIds.incrementAndGet()
            spokenPrefix = ""
        }
        val pair = _state.value.pair
        val detected = result.languageCode ?: translator.detectLanguage(pair, result.text)
        val decision = ConversationLogic.decide(pair, detected, null)
        val turn = AudioModeResolver.turnForLanguage(pair, decision.spokenLanguageCode)
        val sink = AudioModeResolver.liveSpeaker(_state.value.effectiveMode, pair, decision.spokenLanguageCode)
        val translated = try {
            translator.translate(result.text, decision.source, decision.target)
        } catch (error: Exception) {
            Log.e(TAG, "Translation failed", error)
            _state.update {
                it.copy(
                    error = "Could not translate that phrase. Check that language packs finished downloading.",
                    status = "Translation failed",
                )
            }
            null
        }
        val line = ConversationLine(
            id = if (currentUtterance == 0L) utteranceIds.get() else currentUtterance,
            turn = turn,
            original = result.text,
            translation = translated.orEmpty(),
        )
        _state.update {
            val lines = it.lines.toMutableList()
            val index = lines.indexOfLast { existing -> existing.id == line.id }
            if (index >= 0) lines[index] = line else lines.add(line)
            it.copy(
                phase = if (player.isPlaying) SessionPhase.SPEAKING else SessionPhase.LISTENING,
                turn = turn,
                liveTranscript = result.text,
                lastHeard = result.text,
                lastHeardLanguage = decision.source.nativeName,
                lastTranslation = translated ?: it.lastTranslation,
                lastTranslationLanguage = decision.target.nativeName,
                interrupted = false,
                status = speakerLabel(turn),
                error = null,
                lines = lines.takeLast(24),
            )
        }
        if (translated.isNullOrBlank()) return
        val (ready, rest) = ClauseSplitter.completedClauses(translated, result.isFinal)
        val fresh = ready.filter { !spokenPrefix.contains(it) }
        fresh.forEachIndexed { index, clause ->
            queue.enqueue(
                SpeechChunk(
                    utteranceId = currentUtterance,
                    sequence = index,
                    text = clause,
                    languageTag = decision.target.speechTag,
                    sink = sink,
                    speaker = turn,
                    createdAtMs = System.currentTimeMillis(),
                ),
            )
            spokenPrefix += clause
        }
        if (result.isFinal) {
            currentUtterance = 0L
            spokenPrefix = rest
        }
    }

    private suspend fun playbackLoop() {
        while (_state.value.running) {
            val chunk = queue.poll()
            if (chunk == null) {
                delay(40)
                continue
            }
            speakChunk(chunk)
            queue.completeCurrent()
        }
    }

    private suspend fun speakChunk(chunk: SpeechChunk) {
        speech.setTtsPlaying(true)
        val focused = router.prepareSpeaker(chunk.sink)
        _state.update {
            it.copy(
                phase = SessionPhase.SPEAKING,
                status = if (chunk.catchUp) "Catching up" else speakingStatus(chunk.sink, chunk.languageTag),
            )
        }
        val result = player.speak(
            text = chunk.text,
            locale = Locale.forLanguageTag(chunk.languageTag),
            attributes = router.speechAttributes(chunk.sink),
            voiceCallVolume = router.usesVoiceCallVolume(chunk.sink),
        )
        rememberSpoken(chunk.text)
        speech.setTtsPlaying(false)
        router.restoreListeningRoute(_state.value.effectiveMode != AudioMode.PHONE)
        if (!result.spoken) {
            val message = result.message
                ?: if (!focused) "Could not get audio focus to play the translation."
                else "Could not play the translation."
            Log.e(TAG, "Speak failed: $message focus=$focused")
            _state.update {
                it.copy(
                    needsVoiceInstall = result.needsVoiceInstall,
                    voiceMessage = message,
                    error = message,
                    status = message,
                )
            }
        } else if (result.needsVoiceInstall) {
            _state.update { it.copy(needsVoiceInstall = true, voiceMessage = result.message) }
        } else if (!focused) {
            Log.w(TAG, "Spoke without audio focus")
        }
    }

    private fun rememberSpoken(text: String) {
        recentTts.addLast(text)
        while (recentTts.size > 6) recentTts.removeFirst()
    }

    private fun fail(message: String) {
        router.release()
        _state.update {
            it.copy(running = false, phase = SessionPhase.ERROR, status = message, error = message)
        }
    }

    private fun speakerLabel(turn: ConversationTurn): String = when (turn) {
        ConversationTurn.YOU -> "You are speaking"
        ConversationTurn.THEM -> "They are speaking"
        ConversationTurn.OPEN -> "Listening"
    }

    private fun speakingStatus(sink: SpeakerSink, languageTag: String): String {
        val language = Locale.forLanguageTag(languageTag).displayLanguage
        return if (sink == SpeakerSink.BUDS) "Playing $language in your Buds" else "Playing $language on the speaker"
    }

    private fun friendlyError(error: Exception, fallback: String): String {
        val message = error.message.orEmpty()
        return when {
            message.contains("network", ignoreCase = true) ||
                message.contains("download", ignoreCase = true) ->
                "Connect to the internet once so language packs can download."
            else -> fallback
        }
    }

    companion object {
        private const val TAG = "LiveTranslator"
    }
}
