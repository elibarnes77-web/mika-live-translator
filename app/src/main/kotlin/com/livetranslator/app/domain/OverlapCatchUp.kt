package com.livetranslator.app.domain

object OverlapCatchUp {
    fun shouldReplayOther(
        selectedEnded: Boolean,
        otherBufferedFrames: Int,
        minFrames: Int = 8,
    ): Boolean = selectedEnded && otherBufferedFrames >= minFrames
}
