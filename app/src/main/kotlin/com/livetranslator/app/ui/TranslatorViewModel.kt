package com.livetranslator.app.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.livetranslator.app.session.ConversationLine
import kotlinx.coroutines.launch
import com.livetranslator.app.LiveTranslatorApp
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.VoiceChoice
import com.livetranslator.app.domain.LanguageOfflineStatus
import com.livetranslator.app.offline.OfflinePackManager
import com.livetranslator.app.session.TranslatorUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {
    private val session = (application as LiveTranslatorApp).session
    private val offline = OfflinePackManager(application)
    val state: StateFlow<TranslatorUiState> = session.state
    private val _offlineStatuses = MutableStateFlow<List<LanguageOfflineStatus>>(emptyList())
    val offlineStatuses: StateFlow<List<LanguageOfflineStatus>> = _offlineStatuses
    private val _offlineBusy = MutableStateFlow(false)
    val offlineBusy: StateFlow<Boolean> = _offlineBusy
    private val _offlineMessage = MutableStateFlow("Connect to Wi-Fi, then tap Download all.")
    val offlineMessage: StateFlow<String> = _offlineMessage

    fun refreshOffline() {
        viewModelScope.launch {
            _offlineStatuses.value = offline.refresh()
        }
    }

    fun downloadAllOffline() {
        viewModelScope.launch {
            _offlineBusy.value = true
            try {
                offline.downloadAll { message -> _offlineMessage.value = message }
                _offlineStatuses.value = offline.refresh()
            } catch (error: Exception) {
                _offlineMessage.value = error.message ?: "Could not download offline languages."
            } finally {
                _offlineBusy.value = false
            }
        }
    }

    fun downloadLingala() {
        viewModelScope.launch {
            _offlineBusy.value = true
            try {
                offline.downloadLingala { message -> _offlineMessage.value = message }
                _offlineStatuses.value = offline.refresh()
            } catch (error: Exception) {
                _offlineMessage.value = error.message ?: "Could not download the Lingala pack."
            } finally {
                _offlineBusy.value = false
            }
        }
    }

    fun speechSettingsIntent() = offline.speechSettingsIntent()

    fun ttsSettingsIntent() = offline.ttsSettingsIntent()

    fun setMine(language: AppLanguage) {
        session.setMine(language)
    }

    fun setTheirOverride(language: AppLanguage?) {
        session.setTheirOverride(language)
    }

    fun setVoiceChoice(choice: VoiceChoice) {
        session.setVoiceChoice(choice)
    }

    fun cycleMode() = session.cycleMode()

    fun refreshDevices() = session.refreshDevices()

    fun showError(message: String) {
        session.showUiError(message)
    }

    fun clearError() {
        session.clearUiError()
    }

    suspend fun testVoice() = session.testVoice()

    fun voiceInstallIntent() = session.voiceInstallIntent()

    fun translateTyped(text: String) {
        viewModelScope.launch { session.translateTyped(text) }
    }

    fun translatePhoto(bitmap: Bitmap) {
        viewModelScope.launch { session.translatePhoto(bitmap) }
    }

    fun replay(line: ConversationLine) {
        viewModelScope.launch { session.replay(line) }
    }
}
