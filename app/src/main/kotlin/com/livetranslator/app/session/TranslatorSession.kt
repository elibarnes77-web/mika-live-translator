package com.livetranslator.app.session

import android.content.Context
import com.livetranslator.app.audio.AudioRouter
import com.livetranslator.app.data.PreferencesStore
import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.AudioModeResolver
import com.livetranslator.app.domain.ConversationLogic
import com.livetranslator.app.domain.ConversationTurn
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.speech.SpeechEngine
import com.livetranslator.app.translate.OnDeviceTranslator
import com.livetranslator.app.tts.SpeechPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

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

    private val _state = MutableStateFlow(
        TranslatorUiState(
            pair = prefs.loadPair(),
            modeOverride = prefs.loadModeOverride(),
        ),
    )
    val state: StateFlow<TranslatorUiState> = _state

    private var loopJob: Job? = null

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

    fun swapLanguages() {
        setPair(_state.value.pair.swapped())
    }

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
            it.copy(
                running = true,
                phase = SessionPhase.PREPARING,
                status = "Getting ready…",
                error = null,
            )
        }
        loopJob = scope.launch { runLoop() }
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
        speech.stop()
        player.stop()
        router.release()
        _state.update {
            it.copy(
                running = false,
                phase = SessionPhase.IDLE,
                turn = ConversationTurn.OPEN,
                liveTranscript = "",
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

    private suspend fun runLoop() {
        _state.update {
            it.copy(
                running = true,
                phase = SessionPhase.PREPARING,
                status = "Getting ready…",
                error = null,
                liveTranscript = "",
            )
        }
        try {
            player.prepare()
            translator.ensureModels(_state.value.pair) { status ->
                _state.update { it.copy(status = status, phase = SessionPhase.PREPARING) }
            }
        } catch (error: Exception) {
            fail(friendlyError(error, "Need internet once to download language packs."))
            return
        }

        var turn = AudioModeResolver.startingTurn(_state.value.effectiveMode)
        while (scope.isActive && _state.value.running) {
            val snapshot = _state.value
            val mode = snapshot.effectiveMode
            if (mode != AudioMode.BOTH) turn = ConversationTurn.OPEN
            if (mode == AudioMode.BOTH && turn == ConversationTurn.OPEN) turn = ConversationTurn.YOU
            val route = AudioModeResolver.routeFor(mode, turn, snapshot.pair)

            val micReady = router.prepareMic(route.mic)
            if (route.mic == MicSource.BUDS && !micReady) {
                _state.update { it.copy(status = "Buds mic unavailable, using the phone mic") }
                router.prepareMic(MicSource.PHONE)
            }

            _state.update {
                it.copy(
                    phase = SessionPhase.LISTENING,
                    turn = route.turn,
                    liveTranscript = "",
                    status = listeningStatus(mode, route.turn, snapshot.pair),
                    error = null,
                )
            }

            val expected = route.expectedLanguageCode?.let { Languages.byCode(it) }
            val heard = speech.listen(
                languageTag = expected?.speechTag,
                allowedTags = listOf(snapshot.pair.mine.speechTag, snapshot.pair.theirs.speechTag),
                preferredMic = router.preferredMic(if (micReady) route.mic else MicSource.PHONE),
                onPartial = { partial ->
                    _state.update { it.copy(liveTranscript = partial) }
                },
                onReady = {
                    _state.update { it.copy(status = listeningStatus(mode, route.turn, snapshot.pair)) }
                },
            )

            if (!_state.value.running) break
            if (heard.text.isBlank()) {
                delay(180)
                continue
            }

            _state.update {
                it.copy(
                    phase = SessionPhase.TRANSLATING,
                    liveTranscript = heard.text,
                    lastHeard = heard.text,
                    status = "Translating…",
                )
            }

            try {
                val detected = heard.languageCode ?: translator.detectLanguage(snapshot.pair, heard.text)
                val decision = ConversationLogic.decide(snapshot.pair, detected, route.expectedLanguageCode)
                val translated = translator.translate(heard.text, decision.source, decision.target)
                _state.update {
                    it.copy(
                        lastHeard = heard.text,
                        lastTranslation = translated,
                        lastHeardLanguage = decision.source.nativeName,
                        lastTranslationLanguage = decision.target.nativeName,
                        liveTranscript = heard.text,
                    )
                }

                val speakRoute = AudioModeResolver.routeFor(mode, route.turn, snapshot.pair)
                router.prepareSpeaker(speakRoute.speaker)
                _state.update {
                    it.copy(
                        phase = SessionPhase.SPEAKING,
                        status = speakingStatus(speakRoute.speaker, decision.target.nativeName),
                    )
                }
                player.speak(
                    text = translated,
                    locale = Locale.forLanguageTag(decision.target.speechTag),
                    output = router.preferredSpeaker(speakRoute.speaker),
                )
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        error = friendlyError(error, "Could not translate that phrase."),
                        status = "Trying again…",
                    )
                }
                delay(700)
            }

            turn = AudioModeResolver.nextTurn(mode, route.turn)
        }
    }

    private fun fail(message: String) {
        router.release()
        _state.update {
            it.copy(
                running = false,
                phase = SessionPhase.ERROR,
                status = message,
                error = message,
            )
        }
    }

    private fun listeningStatus(mode: AudioMode, turn: ConversationTurn, pair: LanguagePair): String {
        return when {
            mode == AudioMode.BOTH && turn == ConversationTurn.YOU ->
                "Your turn — speak into your Buds"
            mode == AudioMode.BOTH && turn == ConversationTurn.THEM ->
                "Their turn — speak toward the phone"
            mode == AudioMode.BUDS ->
                "Listening with your Buds"
            else ->
                "Listening — ${pair.mine.englishName} or ${pair.theirs.englishName}"
        }
    }

    private fun speakingStatus(speaker: com.livetranslator.app.domain.SpeakerSink, language: String): String {
        return if (speaker == com.livetranslator.app.domain.SpeakerSink.BUDS) {
            "Playing $language in your Buds"
        } else {
            "Playing $language on the speaker"
        }
    }

    private fun friendlyError(error: Exception, fallback: String): String {
        val message = error.message.orEmpty()
        return when {
            message.contains("network", ignoreCase = true) ||
                message.contains("download", ignoreCase = true) ||
                message.contains("Unable to resolve host", ignoreCase = true) ->
                "Connect to the internet once so language packs can download."
            message.contains("unsupported", ignoreCase = true) ->
                "That language pair is not supported yet."
            else -> fallback
        }
    }
}
