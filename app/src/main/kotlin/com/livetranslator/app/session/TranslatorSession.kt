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
import com.livetranslator.app.domain.EchoDetector
import com.livetranslator.app.domain.InterruptLogic
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.MicSource
import com.livetranslator.app.domain.PlaybackQueue
import com.livetranslator.app.domain.SpeakerSink
import com.livetranslator.app.domain.SpeechChunk
import com.livetranslator.app.domain.SpokenClauses
import com.livetranslator.app.domain.VadEvent
import com.livetranslator.app.domain.Voices
import com.livetranslator.app.speech.SpeechEngine
import com.livetranslator.app.speech.SpeechResult
import android.graphics.Bitmap
import com.livetranslator.app.models.ModelStore
import com.livetranslator.app.speech.WhisperEngine
import com.livetranslator.app.translate.BundledTranslator
import com.livetranslator.app.translate.TextReader
import com.livetranslator.app.tts.MikaLanguages
import com.livetranslator.app.tts.MikaSpeaker
import com.livetranslator.app.tts.SpeakResult
import com.livetranslator.app.tts.SpeechPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    private val models = ModelStore(appContext)
    private val whisper = WhisperEngine(models)
    private val speech = SpeechEngine(appContext, whisper)
    private val translator = BundledTranslator(models)
    private val textReader = TextReader()
    private val player = SpeechPlayer(appContext)
    private val mika = MikaSpeaker(appContext)
    private val queue = PlaybackQueue()
    private val events = Channel<SpeechResult>(Channel.BUFFERED)
    private val utteranceIds = AtomicLong(1)

    private val _state = MutableStateFlow(
        TranslatorUiState(
            pair = prefs.loadPair(),
            modeOverride = prefs.loadModeOverride(),
            theirOverride = prefs.loadTheirOverride(),
            voiceNote = MikaLanguages.note(ready = false, prefs.loadVoice()),
            repeatEnglish = prefs.loadRepeatEnglish(),
        ),
    )
    val state: StateFlow<TranslatorUiState> = _state

    private var loopJob: Job? = null
    private var playbackJob: Job? = null
    private var currentUtterance = 0L
    private val spokenClauses = SpokenClauses()
    private val recentTts = ArrayDeque<String>()
    private var bargeIn = false
    private var ttsStartedAtMs = 0L
    private var lastPartialText = ""
    private var lastDetectedCode: String? = null
    private val englishRepeats = java.util.concurrent.ConcurrentHashMap<Long, EnglishRepeatJob>()

    private data class EnglishRepeatJob(val text: String, val sink: SpeakerSink)

    init {
        refreshDevices()
        router.startWatching { refreshDevices() }
        scope.launch(Dispatchers.IO) { prepareMika() }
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

    fun setMine(language: AppLanguage) {
        val partner = if (_state.value.pair.theirs.code == language.code) {
            Languages.fallbackPartner(language)
        } else {
            _state.value.pair.theirs
        }
        prefs.saveMine(language)
        prefs.savePartner(partner)
        val override = _state.value.theirOverride?.takeIf { it.code != language.code }
        if (override == null && _state.value.theirOverride != null) prefs.saveTheirOverride(null)
        _state.update { it.copy(pair = LanguagePair(language, partner), theirOverride = override) }
    }

    fun setTheirOverride(language: AppLanguage?) {
        val mine = _state.value.pair.mine
        val override = language?.takeIf { it.code != mine.code }
        prefs.saveTheirOverride(override)
        _state.update { it.copy(theirOverride = override) }
    }

    fun setVoice(id: String) {
        prefs.saveVoice(id)
        _state.update { it.copy(voiceNote = MikaLanguages.note(it.mikaReady, prefs.loadVoice())) }
    }

    fun currentVoice(): String = prefs.loadVoice()

    fun importedVoices() = com.livetranslator.app.data.ImportedVoiceStore(appContext)

    fun reloadImportedVoices() {
        importedVoices().installIntoVoices()
        mika.reloadImported()
        val selected = prefs.loadVoice()
        if (Voices.all.none { it.id == selected }) {
            prefs.saveVoice("jasmine")
        }
        _state.update { it.copy(voiceNote = MikaLanguages.note(it.mikaReady, prefs.loadVoice())) }
    }

    suspend fun previewImported(table: java.io.File, speed: Float, pitch: Double, pauseMs: Int): String {
        router.prepareSpeaker(SpeakerSink.PHONE)
        val result = mika.previewImported(table, speed, pitch, pauseMs, router.speechAttributes(SpeakerSink.PHONE))
        return if (result.spoken) "Preview played" else (result.message ?: "The preview could not play.")
    }

    fun setRepeatEnglish(enabled: Boolean) {
        prefs.saveRepeatEnglish(enabled)
        _state.update { it.copy(repeatEnglish = enabled) }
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
        lastDetectedCode = null
        if (!models.ready()) {
            fail("Offline models are still being prepared.")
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
        stopPlayback()
        router.release()
        queue.clear()
        englishRepeats.clear()
        lastDetectedCode = null
        _state.update {
            it.copy(
                running = false,
                phase = SessionPhase.IDLE,
                turn = ConversationTurn.OPEN,
                liveTranscript = "",
                interrupted = false,
                voiceLevel = 0f,
                detectedLanguageLabel = "Auto",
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
        mika.shutdown()
        translator.close()
        whisper.close()
        textReader.close()
    }

    suspend fun translateTyped(text: String) {
        translateExternal(text, ConversationTurn.YOU)
    }

    suspend fun translatePhoto(bitmap: Bitmap) {
        try {
            _state.update { it.copy(status = "Reading the photo…", error = null) }
            translateExternal(textReader.read(bitmap), ConversationTurn.YOU)
        } catch (error: Exception) {
            Log.e(TAG, "Camera translation failed", error)
            val message = error.message ?: "Could not read text from that photo."
            _state.update { it.copy(status = message, error = message) }
        }
    }

    suspend fun replay(line: ConversationLine) {
        if (line.translation.isBlank()) return
        val pair = _state.value.pair
        val target = if (line.turn == ConversationTurn.THEM) {
            pair.mine
        } else {
            _state.value.theirOverride ?: pair.theirs
        }
        speakStandalone(line.translation, target.speechTag, SpeakerSink.PHONE)
        if (line.sourceCode.isNotBlank() && line.targetCode.isNotBlank()) {
            repeatEnglishIfNeeded(line.original, line.sourceCode, line.targetCode, line.id, SpeakerSink.PHONE)
        }
    }

    private suspend fun translateExternal(text: String, turn: ConversationTurn) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        try {
            val pair = _state.value.pair
            ensureConversationPacks(pair) { status ->
                _state.update { it.copy(status = status) }
            }
            val detected = translator.detectLanguage(trimmed)
            val decision = rememberDecision(pair, detected)
            val translated = translator.translate(trimmed, decision.source, decision.target)
            val english = englishForRepeat(trimmed, decision.source, decision.target)
            val line = ConversationLine(
                id = utteranceIds.incrementAndGet(),
                turn = turn,
                original = trimmed,
                translation = translated,
                sourceCode = decision.source.code,
                targetCode = decision.target.code,
                englishRepeat = english.orEmpty(),
            )
            _state.update {
                it.copy(
                    lines = (it.lines + line).takeLast(24),
                    lastHeard = trimmed,
                    lastTranslation = translated,
                    status = "Translated",
                    error = null,
                )
            }
            speakStandalone(translated, decision.target.speechTag, SpeakerSink.PHONE)
            if (!english.isNullOrBlank()) speakEnglishRepeat(english, SpeakerSink.PHONE)
        } catch (error: Exception) {
            Log.e(TAG, "Typed translation failed", error)
            val message = friendlyError(error, error.message ?: "Could not translate that text.")
            _state.update { it.copy(status = message, error = message) }
        }
    }

    private suspend fun speakStandalone(text: String, languageTag: String, sink: SpeakerSink) {
        val focused = router.prepareSpeaker(sink)
        val result = speakOutput(text, languageTag, sink)
        if (_state.value.running) {
            router.restoreListeningRoute(_state.value.effectiveMode != AudioMode.PHONE)
            speech.ensureCapture()
        } else {
            router.release()
        }
        if (!result.spoken) {
            val message = result.message ?: MikaLanguages.UNAVAILABLE
            _state.update {
                it.copy(
                    needsVoiceInstall = false,
                    voiceMessage = message,
                    error = if (message == MikaLanguages.UNAVAILABLE) null else message,
                    status = message,
                )
            }
        }
    }

    suspend fun testVoice(): String {
        return try {
            val focused = router.prepareSpeaker(SpeakerSink.PHONE)
            val result = speakOutput("Live Translator is ready.", "en", SpeakerSink.PHONE)
            val message = when {
                result.spoken -> result.message ?: "Voice is working."
                !focused -> result.message ?: "Could not get audio focus to play the test voice."
                else -> result.message ?: MikaLanguages.UNAVAILABLE
            }
            _state.update {
                it.copy(
                    needsVoiceInstall = false,
                    voiceMessage = message,
                    status = if (result.spoken) "Test voice played" else message,
                    error = if (result.spoken || message == MikaLanguages.UNAVAILABLE) null else message,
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
            val pair = _state.value.pair
            ensureConversationPacks(pair) { status ->
                _state.update { it.copy(status = status, phase = SessionPhase.PREPARING) }
            }
        } catch (error: Exception) {
            fail(friendlyError(error, "Could not start offline translation."))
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
        speech.onLanguage = { code ->
            val language = Languages.known(code)
            if (language != null) {
                _state.update { current ->
                    if (!current.running) current
                    else current.copy(detectedLanguageLabel = "Auto · ${language.nativeName}")
                }
            }
        }
        speech.onVad = { _, event, rms -> onVad(event, rms) }
        speech.onLevel = { rms ->
            val level = (rms / 3500f).coerceIn(0f, 1f)
            _state.update { current ->
                if (!current.running) current else current.copy(voiceLevel = level)
            }
        }
        if (!speech.start(
                mics = mics,
                languageTag = snapshot.pair.mine.speechTag,
                allowedTags = Languages.speechTags(),
            )
        ) {
            fail("Could not start the microphone.")
            return
        }
        playbackJob = scope.launch { playbackLoop() }
        _state.update { it.copy(phase = SessionPhase.LISTENING, status = "Listening — just talk") }

        for (event in events) {
            if (!_state.value.running) break
            handleSpeech(latestEvent(event))
        }
    }

    private fun latestEvent(first: SpeechResult): SpeechResult {
        var latest = first
        if (latest.isFinal) return latest
        while (true) {
            val next = events.tryReceive().getOrNull() ?: break
            if (next.isFinal) {
                if (latest.text.isNotBlank() && latest.text != next.text) {
                    pendingPartial = latest
                }
                return next
            }
            latest = next
        }
        return latest
    }

    private var pendingPartial: SpeechResult? = null

    private fun onVad(event: VadEvent, rms: Float) {
        val level = (rms / 3500f).coerceIn(0f, 1f)
        _state.update { it.copy(voiceLevel = if (event == VadEvent.SPEECH_END) 0f else level) }
        val looksLikeEcho = EchoDetector.looksLikeEcho(
            ttsPlaying = outputPlaying(),
            msSinceTtsStart = System.currentTimeMillis() - ttsStartedAtMs,
            rms = rms,
        )
        val action = InterruptLogic.onVad(event, outputPlaying(), looksLikeEcho)
        when (action) {
            com.livetranslator.app.domain.InterruptAction.DUCK -> player.duck()
            com.livetranslator.app.domain.InterruptAction.STOP_AND_LISTEN -> {
                bargeIn = true
                speech.markBargeIn()
                stopPlayback()
                englishRepeats.clear()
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
        pendingPartial?.let { partial ->
            pendingPartial = null
            if (partial.text.isNotBlank()) handleSpeech(partial)
        }
        if (InterruptLogic.shouldDropTranscript(result.text, recentTts.toList(), outputPlaying(), bargeIn)) {
            if (result.isFinal) bargeIn = false
            return
        }
        if (outputPlaying() && !bargeIn) {
            bargeIn = true
            speech.markBargeIn()
            stopPlayback()
            englishRepeats.clear()
            val interrupted = queue.interrupt(System.currentTimeMillis())
            queue.offerCatchUp(interrupted.catchUp)
            _state.update {
                it.copy(interrupted = true, phase = SessionPhase.LISTENING, status = "Interrupted — listening")
            }
        }
        if (result.isFinal) bargeIn = false
        val heard = result
        if (!heard.isFinal && heard.text == lastPartialText) return
        lastPartialText = if (heard.isFinal) "" else heard.text
        if (currentUtterance == 0L) {
            currentUtterance = utteranceIds.incrementAndGet()
            spokenClauses.clear()
            val dropped = queue.dropOlderThan(currentUtterance)
            englishRepeats.keys.removeIf { it < currentUtterance }
            if (dropped.isNotEmpty() && outputPlaying()) stopPlayback()
        }
        val pair = _state.value.pair
        val transcriptCode = try {
            translator.detectLanguage(heard.text)
        } catch (error: Exception) {
            Log.w(TAG, "Transcript language ID failed", error)
            null
        }
        val detected = ConversationLogic.chooseSpokenLanguage(
            recognizerCode = heard.languageCode,
            transcriptCode = transcriptCode,
            myLanguage = pair.mine,
            transcript = heard.text,
            lastDetected = lastDetectedCode,
        )
        val decision = rememberDecision(pair, detected)
        val turn = decision.turn
        val sink = AudioModeResolver.liveSpeaker(_state.value.effectiveMode, _state.value.pair, decision.spokenLanguageCode)
        val translated = try {
            translator.ensurePair(decision.source, decision.target) { status ->
                _state.update { it.copy(status = status) }
            }
            translator.translate(heard.text, decision.source, decision.target)
        } catch (error: Exception) {
            Log.e(TAG, "Translation failed", error)
            _state.update {
                it.copy(
                    error = "Could not translate that phrase.",
                    status = "Translation failed",
                )
            }
            null
        }
        val lineId = if (currentUtterance == 0L) utteranceIds.get() else currentUtterance
        val english = if (heard.isFinal && !translated.isNullOrBlank()) {
            englishForRepeat(heard.text, decision.source, decision.target)
        } else {
            null
        }
        if (heard.isFinal && !english.isNullOrBlank()) {
            englishRepeats[lineId] = EnglishRepeatJob(english, listenerSink())
        }
        val line = ConversationLine(
            id = lineId,
            turn = turn,
            original = heard.text,
            translation = translated.orEmpty(),
            sourceCode = decision.source.code,
            targetCode = decision.target.code,
            englishRepeat = english.orEmpty(),
        )
        _state.update {
            val lines = it.lines.toMutableList()
            val index = lines.indexOfLast { existing -> existing.id == line.id }
            if (index >= 0) lines[index] = line else lines.add(line)
            it.copy(
                phase = if (outputPlaying()) SessionPhase.SPEAKING else SessionPhase.LISTENING,
                turn = turn,
                liveTranscript = heard.text,
                lastHeard = heard.text,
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
        val (ready, _) = ClauseSplitter.completedClauses(translated, heard.isFinal)
        val fresh = spokenClauses.takeFresh(ready)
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
        }
        if (heard.isFinal) {
            currentUtterance = 0L
            spokenClauses.clear()
        }
    }

    private suspend fun playbackLoop() {
        while (_state.value.running) {
            val chunk = queue.poll()
            if (chunk == null) {
                val repeat = takeReadyRepeat()
                if (repeat != null) {
                    speakEnglishRepeat(repeat.text, repeat.sink)
                } else {
                    delay(40)
                }
                continue
            }
            speakChunk(chunk)
            queue.completeCurrent()
            val repeat = englishRepeats[chunk.utteranceId]
            if (repeat != null && queue.snapshot().none { it.utteranceId == chunk.utteranceId }) {
                englishRepeats.remove(chunk.utteranceId)
                speakEnglishRepeat(repeat.text, repeat.sink)
            }
        }
    }

    private suspend fun speakChunk(chunk: SpeechChunk) {
        speech.setTtsPlaying(true)
        ttsStartedAtMs = System.currentTimeMillis()
        val focused = router.prepareSpeaker(chunk.sink)
        speech.ensureCapture()
        _state.update {
            it.copy(
                phase = SessionPhase.SPEAKING,
                status = if (chunk.catchUp) "Catching up" else speakingStatus(chunk.sink, chunk.languageTag),
            )
        }
        val result = speakOutput(chunk.text, chunk.languageTag, chunk.sink)
        rememberSpoken(chunk.text)
        speech.setTtsPlaying(false)
        router.restoreListeningRoute(_state.value.effectiveMode != AudioMode.PHONE)
        speech.ensureCapture()
        if (!result.spoken) {
            val message = result.message ?: MikaLanguages.UNAVAILABLE
            Log.e(TAG, "Speak failed: $message focus=$focused")
            _state.update {
                it.copy(
                    needsVoiceInstall = false,
                    voiceMessage = message,
                    error = null,
                    status = message,
                )
            }
        } else if (result.needsVoiceInstall) {
            _state.update { it.copy(needsVoiceInstall = true, voiceMessage = result.message) }
        } else if (!focused) {
            Log.w(TAG, "Spoke without audio focus")
        }
    }

    private fun rememberDecision(
        pair: LanguagePair,
        detected: String?,
    ): com.livetranslator.app.domain.TranslationDecision {
        val decision = ConversationLogic.decide(pair.mine, pair.theirs, detected, _state.value.theirOverride)
        lastDetectedCode = decision.spokenLanguageCode
        if (decision.partnerLanguage.code != pair.theirs.code) {
            prefs.savePartner(decision.partnerLanguage)
        }
        _state.update {
            it.copy(
                pair = it.pair.copy(theirs = decision.partnerLanguage),
                detectedLanguageLabel = "Auto · ${decision.source.nativeName}",
            )
        }
        return decision
    }

    private fun outputPlaying(): Boolean = player.isPlaying || mika.isPlaying

    private fun stopPlayback() {
        player.stop()
        mika.stop()
    }

    private suspend fun ensureConversationPacks(pair: LanguagePair, onStatus: (String) -> Unit) {
        withContext(Dispatchers.IO) {
            if (!models.ready()) models.install { message, _ -> onStatus(message) }
            whisper.prepare()
            translator.prepare()
        }
        val outgoing = _state.value.theirOverride ?: pair.theirs
        translator.ensurePair(pair.mine, outgoing, onStatus)
    }

    private fun englishForRepeat(original: String, source: AppLanguage, target: AppLanguage): String? {
        if (!com.livetranslator.app.domain.EnglishRepeat.needed(_state.value.repeatEnglish, target.code)) return null
        return try {
            if (com.livetranslator.app.domain.EnglishRepeat.usesTranscript(source.code)) {
                original.trim().ifBlank { null }
            } else {
                translator.translate(original, source, Languages.english).trim().ifBlank { null }
            }
        } catch (error: Exception) {
            Log.w(TAG, "English repeat translation failed", error)
            null
        }
    }

    private suspend fun repeatEnglishIfNeeded(
        original: String,
        sourceCode: String,
        targetCode: String,
        lineId: Long,
        sink: SpeakerSink,
    ) {
        val source = Languages.known(sourceCode) ?: return
        val target = Languages.known(targetCode) ?: return
        val english = englishForRepeat(original, source, target) ?: return
        _state.update { current ->
            current.copy(
                lines = current.lines.map { line ->
                    if (line.id == lineId) line.copy(englishRepeat = english) else line
                },
            )
        }
        speakEnglishRepeat(english, sink)
    }

    private fun listenerSink(): SpeakerSink {
        val mode = _state.value.effectiveMode
        return if (mode == AudioMode.BUDS || mode == AudioMode.BOTH) SpeakerSink.BUDS else SpeakerSink.PHONE
    }

    private fun takeReadyRepeat(): EnglishRepeatJob? {
        val busy = queue.snapshot().map { it.utteranceId }.toSet()
        val id = englishRepeats.keys.firstOrNull { it !in busy } ?: return null
        return englishRepeats.remove(id)
    }

    private suspend fun speakEnglishRepeat(text: String, sink: SpeakerSink) {
        if (text.isBlank() || bargeIn) return
        _state.update { it.copy(status = "Repeating in English", phase = SessionPhase.SPEAKING) }
        for (clause in ClauseSplitter.split(text)) {
            if (bargeIn) return
            speakStandaloneChunk(clause, "en", sink)
            if (bargeIn) return
        }
        if (_state.value.running && !bargeIn) {
            _state.update { it.copy(phase = SessionPhase.LISTENING, status = "Listening — just talk") }
        }
    }

    private suspend fun speakStandaloneChunk(text: String, languageTag: String, sink: SpeakerSink) {
        speech.setTtsPlaying(true)
        ttsStartedAtMs = System.currentTimeMillis()
        router.prepareSpeaker(sink)
        if (_state.value.running) speech.ensureCapture()
        speakOutput(text, languageTag, sink)
        rememberSpoken(text)
        speech.setTtsPlaying(false)
        if (_state.value.running) {
            router.restoreListeningRoute(_state.value.effectiveMode != AudioMode.PHONE)
            speech.ensureCapture()
        }
    }

    private suspend fun speakOutput(text: String, languageTag: String, sink: SpeakerSink): SpeakResult {
        if (!MikaLanguages.supports(languageTag)) {
            return SpeakResult(spoken = false, engine = "mika", message = MikaLanguages.UNAVAILABLE)
        }
        val spoken = mika.speak(
            text = text,
            languageTag = languageTag,
            attributes = router.speechAttributes(sink),
            voiceCallVolume = router.usesVoiceCallVolume(sink),
        )
        if (spoken.spoken) return spoken
        Log.w(TAG, "Mika voice failed: ${spoken.message}")
        return spoken.copy(message = spoken.message ?: MikaLanguages.UNAVAILABLE)
    }

    private fun prepareMika() {
        val ready = try {
            mika.prepare()
        } catch (error: Exception) {
            Log.e(TAG, "Mika voice files could not be prepared", error)
            false
        }
        val message = if (ready) {
            MikaLanguages.note(ready = true, prefs.loadVoice())
        } else {
            mika.lastError ?: "Mika's voice could not start."
        }
        _state.update {
            it.copy(
                mikaReady = ready,
                voiceNote = message,
            )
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
            message.contains("model", ignoreCase = true) ->
                "Offline models are not ready yet."
            else -> fallback
        }
    }

    companion object {
        private const val TAG = "LiveTranslator"
    }
}
