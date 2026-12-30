package com.livetranslator.app.data

import android.content.Context
import com.livetranslator.app.domain.AppLanguage
import com.livetranslator.app.domain.AudioMode
import com.livetranslator.app.domain.LanguagePair
import com.livetranslator.app.domain.Languages
import com.livetranslator.app.domain.Voices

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

    fun loadRepeatEnglish(): Boolean = prefs.getBoolean(KEY_REPEAT_ENGLISH, false)

    fun saveRepeatEnglish(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REPEAT_ENGLISH, enabled).apply()
    }

    fun loadVoice(): String = Voices.known(prefs.getString(KEY_VOICE, null)).id

    fun saveVoice(id: String) {
        prefs.edit().putString(KEY_VOICE, Voices.known(id).id).apply()
    }

    fun lastUpdateCheckMs(): Long = prefs.getLong(KEY_UPDATE_CHECK, 0L)

    fun saveUpdateCheckMs(now: Long) {
        prefs.edit().putLong(KEY_UPDATE_CHECK, now).apply()
    }

    companion object {
        private const val PREFS = "live_translator"
        private const val KEY_MINE = "mine"
        private const val KEY_THEIRS = "theirs"
        private const val KEY_MODE = "mode"
        private const val KEY_THEIR_OVERRIDE = "their_override"
        private const val KEY_UPDATE_CHECK = "update_check_ms"
        private const val KEY_VOICE = "voice"
        private const val KEY_REPEAT_ENGLISH = "repeat_english"
        private const val AUTO = "auto"
    }
}
