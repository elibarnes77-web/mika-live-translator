package com.livetranslator.app.data

import android.content.Context
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.VoiceChoice

class PreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadPair(): LanguagePair = LanguagePair(
        mine = Languages.byCode(prefs.getString(KEY_MINE, Languages.english.code) ?: Languages.english.code),
        theirs = Languages.byCode(prefs.getString(KEY_THEIRS, Languages.spanish.code) ?: Languages.spanish.code),
    )

    fun saveMine(language: AppLanguage) {
        prefs.edit().putString(KEY_MINE, language.code).apply()
    }

    fun savePartner(language: AppLanguage) {
        prefs.edit().putString(KEY_THEIRS, language.code).apply()
    }

    fun savePair(pair: LanguagePair) {
        prefs.edit()
            .putString(KEY_MINE, pair.mine.code)
            .putString(KEY_THEIRS, pair.theirs.code)
            .apply()
    }

    fun loadModeOverride(): AudioMode {
        val raw = prefs.getString(KEY_MODE, AudioMode.AUTO.name) ?: AudioMode.AUTO.name
        return runCatching { AudioMode.valueOf(raw) }.getOrDefault(AudioMode.AUTO)
    }

    fun saveModeOverride(mode: AudioMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun loadTheirOverride(): AppLanguage? {
        val code = prefs.getString(KEY_THEIR_OVERRIDE, null)?.trim().orEmpty()
        if (code.isEmpty() || code == AUTO) return null
        return Languages.known(code)
    }

    fun saveTheirOverride(language: AppLanguage?) {
        prefs.edit().putString(KEY_THEIR_OVERRIDE, language?.code ?: AUTO).apply()
    }

    fun loadVoiceChoice(): VoiceChoice {
        val raw = prefs.getString(KEY_VOICE, VoiceChoice.MIKA.name) ?: VoiceChoice.MIKA.name
        return runCatching { VoiceChoice.valueOf(raw) }.getOrDefault(VoiceChoice.MIKA)
    }

    fun saveVoiceChoice(choice: VoiceChoice) {
        prefs.edit().putString(KEY_VOICE, choice.name).apply()
    }

    companion object {
        private const val PREFS = "live_translator"
        private const val KEY_MINE = "mine"
        private const val KEY_THEIRS = "theirs"
        private const val KEY_MODE = "mode"
        private const val KEY_THEIR_OVERRIDE = "their_override"
        private const val KEY_VOICE = "voice"
        private const val AUTO = "auto"
    }
}
