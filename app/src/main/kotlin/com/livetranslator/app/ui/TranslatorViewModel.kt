package com.livetranslator.app.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.livetranslator.app.LiveTranslatorApp
import com.livetranslator.app.data.ImportedVoiceStore
import com.livetranslator.app.data.PreferencesStore
import com.livetranslator.app.domain.ImportedVoiceDraft
import com.livetranslator.app.domain.VoiceChoice
import com.livetranslator.app.domain.VoiceImport
import com.livetranslator.app.domain.VoiceImportException
import com.livetranslator.app.domain.Voices
import android.provider.OpenableColumns
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.models.ModelStore
import com.livetranslator.app.offline.WifiGate
import com.livetranslator.app.session.ConversationLine
import com.livetranslator.app.session.TranslatorUiState
import com.livetranslator.app.update.AppVersions
import com.livetranslator.app.update.ReleaseUpdate
import com.livetranslator.app.update.UpdateClient
import com.livetranslator.app.update.UpdateDownloadSnapshot
import com.livetranslator.app.update.UpdateDownloads
import com.livetranslator.app.update.UpdateMessages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class UpdateUi(
    val title: String? = null,
    val notes: String? = null,
    val progress: String? = null,
    val progressFraction: Float? = null,
    val readyApk: String? = null,
    val failed: Boolean = false,
    val downloading: Boolean = false,
    val browserUrl: String? = null,
)

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {
    private val session = (application as LiveTranslatorApp).session
    private val prefs = PreferencesStore(application)
    private val models = ModelStore(application)
    val state: StateFlow<TranslatorUiState> = session.state
    private val _setupMessage = MutableStateFlow("Preparing offline models")
    val setupMessage: StateFlow<String> = _setupMessage
    private val _setupProgress = MutableStateFlow(0f)
    val setupProgress: StateFlow<Float> = _setupProgress
    private val _setupError = MutableStateFlow<String?>(null)
    val setupError: StateFlow<String?> = _setupError
    private val _ready = MutableStateFlow(models.ready())
    val ready: StateFlow<Boolean> = _ready
    private val _update = MutableStateFlow(UpdateUi())
    val update: StateFlow<UpdateUi> = _update
    private var pending: ReleaseUpdate? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                models.install { message, progress ->
                    _setupMessage.value = message
                    _setupProgress.value = progress
                }
                _ready.value = true
            } catch (error: Exception) {
                _setupError.value = error.message ?: "Could not prepare offline models."
            }
        }
        UpdateDownloads.restore(application)
        viewModelScope.launch {
            UpdateDownloads.state.collect { snapshot ->
                applyDownload(snapshot)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val phase = UpdateDownloads.state.value.phase
                if (phase == UpdateDownloadSnapshot.PHASE_DOWNLOADING ||
                    phase == UpdateDownloadSnapshot.PHASE_VERIFYING
                ) {
                    UpdateDownloads.refresh(getApplication())
                    delay(500)
                } else {
                    delay(1_000)
                }
            }
        }
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (!manual && now - prefs.lastUpdateCheckMs() < DAY_MS) return@launch
            val release = try {
                UpdateClient.fetchLatest()
            } catch (_: Exception) {
                // Offline or GitHub unreachable: stay quiet and try again next launch.
                return@launch
            }
            prefs.saveUpdateCheckMs(now)
            if (release == null) {
                if (manual) {
                    _update.value = UpdateUi(progress = null, title = null)
                }
                return@launch
            }
            val local = packageVersion()
            if (!AppVersions.isNewer(release.tag, local)) {
                if (manual) _update.value = UpdateUi(title = "You have the latest version")
                return@launch
            }
            val download = UpdateDownloads.state.value
            if (download.phase == UpdateDownloadSnapshot.PHASE_DOWNLOADING ||
                download.phase == UpdateDownloadSnapshot.PHASE_VERIFYING ||
                download.phase == UpdateDownloadSnapshot.PHASE_READY
            ) {
                pending = download.release ?: release
                applyDownload(download)
                return@launch
            }
            pending = release
            _update.value = UpdateUi(
                title = "Update available",
                notes = release.notes.ifBlank { release.tag },
                browserUrl = release.apkUrl,
            )
        }
    }

    fun downloadUpdate() {
        val release = pending ?: UpdateDownloads.state.value.release ?: return
        pending = release
        val retry = _update.value.failed
        if (!WifiGate.isWifi(getApplication()) && !retry) {
            _update.value = _update.value.copy(
                title = "Update available",
                progress = UpdateMessages.WIFI,
                browserUrl = release.apkUrl,
            )
        }
        UpdateDownloads.start(getApplication(), release, retry = retry)
    }

    fun refreshUpdateDownload() {
        UpdateDownloads.refresh(getApplication())
        applyDownload(UpdateDownloads.state.value)
    }

    private fun applyDownload(snapshot: UpdateDownloadSnapshot) {
        val release = snapshot.release ?: return
        if (snapshot.phase == UpdateDownloadSnapshot.PHASE_IDLE) return
        pending = release
        val fraction = if (snapshot.total > 0L) {
            (snapshot.copied.toFloat() / snapshot.total.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        _update.value = UpdateUi(
            title = "Update available",
            notes = release.notes.ifBlank { release.tag },
            progress = snapshot.message,
            progressFraction = if (snapshot.phase == UpdateDownloadSnapshot.PHASE_DOWNLOADING) fraction else null,
            readyApk = snapshot.readyPath,
            failed = snapshot.phase == UpdateDownloadSnapshot.PHASE_FAILED,
            downloading = snapshot.phase == UpdateDownloadSnapshot.PHASE_DOWNLOADING ||
                snapshot.phase == UpdateDownloadSnapshot.PHASE_VERIFYING,
            browserUrl = release.apkUrl,
        )
    }

    fun installIntent(): Intent? {
        val path = _update.value.readyApk ?: return null
        val app = getApplication<Application>()
        val apk = File(path)
        if (!apk.isFile) return null
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun setRepeatEnglish(enabled: Boolean) = session.setRepeatEnglish(enabled)
    fun setVoice(id: String) = session.setVoice(id)
    fun currentVoice(): String = session.currentVoice()
    fun voiceChoices(): List<VoiceChoice> = Voices.all

    fun readVoice(uri: Uri): Result<ImportedVoiceDraft> = runCatching {
        val app = getApplication<Application>()
        val name = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: "voice.bin"
        val bytes = app.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: error("That file could not be opened.")
        VoiceImport.read(name, bytes)
    }.recoverCatching { error ->
        throw VoiceImportException(error.message ?: "That voice could not be added.")
    }

    suspend fun previewAndSave(draft: ImportedVoiceDraft, name: String): String {
        val app = getApplication<Application>()
        val temp = File(app.cacheDir, "voice-preview.bin")
        temp.writeBytes(draft.bytes)
        val preview = session.previewImported(temp, draft.speed, draft.pitch, draft.pauseMs)
        val saved = ImportedVoiceStore(app).save(draft, name)
        session.reloadImportedVoices()
        session.setVoice(saved.id)
        temp.delete()
        return if (preview == "Preview played") "Voice saved." else "Voice saved. $preview"
    }

    fun renameVoice(id: String, name: String) {
        ImportedVoiceStore(getApplication()).rename(id, name)
        session.reloadImportedVoices()
    }

    fun deleteVoice(id: String) {
        ImportedVoiceStore(getApplication()).delete(id)
        if (session.currentVoice() == id) session.setVoice("jasmine")
        session.reloadImportedVoices()
    }
    fun setMine(language: AppLanguage) = session.setMine(language)
    fun setTheirOverride(language: AppLanguage?) = session.setTheirOverride(language)
    fun cycleMode() = session.cycleMode()
    fun refreshDevices() = session.refreshDevices()
    fun showError(message: String) = session.showUiError(message)
    fun clearError() = session.clearUiError()
    suspend fun testVoice() = session.testVoice()
    fun translateTyped(text: String) {
        viewModelScope.launch { session.translateTyped(text) }
    }
    fun translatePhoto(bitmap: Bitmap) {
        viewModelScope.launch { session.translatePhoto(bitmap) }
    }
    fun replay(line: ConversationLine) {
        viewModelScope.launch { session.replay(line) }
    }

    private fun packageVersion(): String {
        val app = getApplication<Application>()
        return app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "0"
    }

    companion object {
        private const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
