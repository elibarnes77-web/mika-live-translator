package com.livetranslator.app.domain

object EnglishRepeat {
    fun needed(enabled: Boolean, targetCode: String): Boolean =
        enabled && Languages.normalize(targetCode) != "en"

    fun usesTranscript(sourceCode: String): Boolean =
        Languages.normalize(sourceCode) == "en"
}
