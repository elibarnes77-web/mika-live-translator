package com.livetranslator.app.offline

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.livetranslator.app.domain.CheckState
import com.livetranslator.app.domain.LanguageOfflineStatus
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.OfflineBackend
import com.livetranslator.app.domain.OfflineCatalog
import com.livetranslator.app.domain.OfflineLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume

class OfflinePackManager(context: Context) {
    private val appContext = context.applicationContext
    val lingalaPack = LingalaPack(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    suspend fun refresh(): List<LanguageOfflineStatus> = withContext(Dispatchers.IO) {
        val tts = openTts()
        try {
            OfflineCatalog.screenLanguages.map { language -> statusFor(language, tts) }
        } finally {
            tts?.shutdown()
        }
    }

    suspend fun downloadAll(onStatus: (String) -> Unit) {
        requireWifi()
        val conditions = DownloadConditions.Builder().requireWifi().build()
        val manager = RemoteModelManager.getInstance()
        val codes = OfflineCatalog.downloadable()
            .map { Languages.translateCode(it.language.code) }
            .distinct()
        codes.forEachIndexed { index, code ->
            onStatus("Downloading translation ${index + 1} of ${codes.size}…")
            val model = TranslateRemoteModel.Builder(code).build()
            if (!manager.isModelDownloaded(model).await()) {
                manager.download(model, conditions).await()
            }
        }
        onStatus("Asking the phone to download offline speech models…")
        triggerSpeechDownloads(OfflineCatalog.downloadable().flatMap { Languages.speechCandidates(it.language) })
        onStatus("Translation packs are ready. If Hear or Speak is still open, tap it and install the offline language or voice.")
    }

    suspend fun downloadLingala(onStatus: (String) -> Unit) {
        requireWifi()
        withContext(Dispatchers.IO) { lingalaPack.download(onStatus) }
        onStatus("Lingala pack downloaded.")
    }

    fun speechSettingsIntent(): Intent =
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun ttsSettingsIntent(): Intent =
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private suspend fun statusFor(language: OfflineLanguage, tts: TextToSpeech?): LanguageOfflineStatus {
        if (language.backend == OfflineBackend.UNAVAILABLE) {
            return LanguageOfflineStatus(language, CheckState.UNAVAILABLE, CheckState.UNAVAILABLE, CheckState.UNAVAILABLE, language.note)
        }
        if (language.backend == OfflineBackend.LINGALA_PACK) {
            val translate = if (lingalaPack.translationReady()) CheckState.READY else CheckState.MISSING
            val hear = if (lingalaPack.hearReady()) CheckState.READY else CheckState.MISSING
            val speak = if (lingalaPack.speakReady()) CheckState.READY else CheckState.MISSING
            val detail = if (translate == CheckState.READY && hear == CheckState.READY && speak == CheckState.READY) {
                "Lingala pack is on this phone."
            } else {
                "Optional Wi-Fi download, about 1.7 GB. Includes Lingala hearing, translation, and voice."
            }
            return LanguageOfflineStatus(language, translate, hear, speak, detail)
        }
        val translateCode = Languages.translateCode(language.language.code)
        val translate = if (modelDownloaded(translateCode) && modelDownloaded(TranslateLanguage.ENGLISH)) {
            CheckState.READY
        } else {
            CheckState.MISSING
        }
        val hear = speechState(language)
        val speak = ttsState(tts, language)
        val detail = buildString {
            append(language.note)
            if (hear == CheckState.NEEDS_SYSTEM) append(" Tap Hear to open speech settings and download the offline language.")
            if (speak == CheckState.NEEDS_SYSTEM || speak == CheckState.MISSING) {
                append(" Tap Speak to open voice settings and install the offline voice.")
            }
        }
        return LanguageOfflineStatus(language, translate, hear, speak, detail)
    }

    private suspend fun modelDownloaded(code: String): Boolean {
        val tag = TranslateLanguage.fromLanguageTag(code) ?: return false
        return RemoteModelManager.getInstance().isModelDownloaded(TranslateRemoteModel.Builder(tag).build()).await()
    }

    private suspend fun speechState(language: OfflineLanguage): CheckState {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)) {
            return CheckState.NEEDS_SYSTEM
        }
        val installed = withTimeoutOrNull(8_000) { installedSpeechLanguages() } ?: emptySet()
        val candidates = Languages.speechCandidates(language.language).map { it.lowercase() }
        val ready = installed.any { tag ->
            val normalized = tag.lowercase()
            candidates.any { candidate -> normalized == candidate || normalized.startsWith("$candidate-") || candidate.startsWith("$normalized-") }
        }
        return if (ready) CheckState.READY else CheckState.NEEDS_SYSTEM
    }

    private suspend fun installedSpeechLanguages(): Set<String> = suspendCancellableCoroutine { cont ->
        mainHandler.post {
            val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            recognizer.checkRecognitionSupport(
                intent,
                executor,
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        recognizer.destroy()
                        if (cont.isActive) cont.resume(recognitionSupport.installedOnDeviceLanguages.toSet())
                    }

                    override fun onError(error: Int) {
                        recognizer.destroy()
                        if (cont.isActive) cont.resume(emptySet())
                    }
                },
            )
        }
    }

    private suspend fun triggerSpeechDownloads(tags: List<String>) {
        if (Build.VERSION.SDK_INT < 33) return
        tags.distinct().forEach { tag ->
            withContext(Dispatchers.Main) {
                val recognizer = if (SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(appContext)
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                }
                runCatching { recognizer.triggerModelDownload(intent) }
                mainHandler.postDelayed({ recognizer.destroy() }, 2_500)
            }
            delay(300)
        }
    }

    private fun ttsState(tts: TextToSpeech?, language: OfflineLanguage): CheckState {
        val engine = tts ?: return CheckState.NEEDS_SYSTEM
        val locales = Languages.speechCandidates(language.language).map { Locale.forLanguageTag(it) }
        val voices = engine.voices.orEmpty()
        val offlineVoice = voices.any { voice ->
            !voice.isNetworkConnectionRequired &&
                locales.any { locale -> voice.locale.language == locale.language || Languages.normalize(voice.locale.toLanguageTag()) == language.language.code } &&
                voice.quality >= Voice.QUALITY_NORMAL
        }
        return if (offlineVoice) CheckState.READY else CheckState.NEEDS_SYSTEM
    }

    private suspend fun openTts(): TextToSpeech? = suspendCancellableCoroutine { cont ->
        lateinit var created: TextToSpeech
        created = TextToSpeech(appContext) { status ->
            if (!cont.isActive) return@TextToSpeech
            if (status == TextToSpeech.SUCCESS) cont.resume(created) else cont.resume(null)
        }
        cont.invokeOnCancellation { created.shutdown() }
    }

    private fun requireWifi() {
        if (!WifiGate.isWifi(appContext)) {
            error("Connect to Wi-Fi before downloading offline languages.")
        }
    }
}
