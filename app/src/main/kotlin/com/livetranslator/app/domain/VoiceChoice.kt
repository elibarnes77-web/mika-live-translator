package com.livetranslator.app.domain

enum class VoiceChoice(val label: String) {
    MIKA("Mika"),
    MIKA_SOFT("Mika Soft"),
    SYSTEM("System"),
    ;

    val usesMika: Boolean get() = this != SYSTEM
}
