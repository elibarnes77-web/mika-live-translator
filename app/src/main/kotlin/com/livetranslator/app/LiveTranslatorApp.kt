package com.livetranslator.app

import android.app.Application
import com.livetranslator.app.data.ImportedVoiceStore
import com.livetranslator.app.domain.Voices
import com.livetranslator.app.session.TranslatorSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LiveTranslatorApp : Application() {
    lateinit var session: TranslatorSession
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        assets.open("voices.txt").bufferedReader().use { Voices.install(it.readText()) }
        ImportedVoiceStore(this).installIntoVoices()
        session = TranslatorSession(this, scope)
    }
}
