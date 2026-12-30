package com.livetranslator.app.domain

data class MicEnergy(
    val source: MicSource,
    val rms: Float,
    val speaking: Boolean,
    val onsetMs: Long,
)

object SpeakerPriority {
    fun pick(
        candidates: List<MicEnergy>,
        current: MicSource?,
        nowMs: Long,
    ): MicSource? {
        val active = candidates.filter { it.speaking }
        if (active.isEmpty()) return current
        val newest = active.maxBy { it.onsetMs }
        val loudest = active.maxBy { it.rms }
        val recentBargeIn = nowMs - newest.onsetMs <= 700L
        return when {
            recentBargeIn -> newest.source
            loudest.rms >= (active.minOf { it.rms } * 1.25f) -> loudest.source
            current != null && active.any { it.source == current } -> current
            else -> loudest.source
        }
    }
}
