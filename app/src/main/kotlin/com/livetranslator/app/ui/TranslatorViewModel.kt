package com.livetranslator.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.livetranslator.app.LiveTranslatorApp
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.session.TranslatorUiState
import kotlinx.coroutines.flow.StateFlow

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {
    private val session = (application as LiveTranslatorApp).session
    val state: StateFlow<TranslatorUiState> = session.state

    fun setMine(language: AppLanguage) {
        val current = session.state.value.pair
        val theirs = if (language.code == current.theirs.code) current.mine else current.theirs
        session.setPair(LanguagePair(language, theirs))
    }

    fun setTheirs(language: AppLanguage) {
        val current = session.state.value.pair
        val mine = if (language.code == current.mine.code) current.theirs else current.mine
        session.setPair(LanguagePair(mine, language))
    }

    fun swapLanguages() = session.swapLanguages()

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
}
