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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class UpdateUi(
    val title: String? = null,
    val notes: String? = null,
    val progress: String? = null,
    val readyApk: String? = null,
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
            pending = release
            _update.value = UpdateUi(
                title = "Update available",
                notes = release.notes.ifBlank { release.tag },
            )
        }
    }

    fun downloadUpdate() {
        val release = pending ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val wifi = WifiGate.isWifi(getApplication())
            if (!wifi) {
                _update.value = _update.value.copy(progress = "Wi-Fi is recommended. The download is large.")
            }
            val apk = File(getApplication<Application>().cacheDir, "updates/${release.apkName}")
            try {
                UpdateClient.download(release, apk) { copied, total ->
                    val label = if (total > 0) {
                        "Downloading ${(copied * 100 / total).coerceAtMost(100)}%"
                    } else {
                        "Downloading…"
                    }
                    _update.value = _update.value.copy(title = "Update available", progress = label)
                }
                _update.value = _update.value.copy(progress = "Ready to install", readyApk = apk.absolutePath)
            } catch (error: Exception) {
                _update.value = _update.value.copy(progress = error.message ?: "Could not download the update.")
            }
        }
    }

    fun installIntent(): Intent? {
        val path = _update.value.readyApk ?: return null
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", File(path))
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
