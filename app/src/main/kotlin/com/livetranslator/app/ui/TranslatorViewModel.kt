package com.livetranslator.app.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.livetranslator.app.session.ConversationLine
import kotlinx.coroutines.launch
import com.livetranslator.app.LiveTranslatorApp
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.session.TranslatorUiState
import kotlinx.coroutines.flow.StateFlow

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {
    private val session = (application as LiveTranslatorApp).session
    val state: StateFlow<TranslatorUiState> = session.state

    fun setMine(language: AppLanguage) {
        session.setMine(language)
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
