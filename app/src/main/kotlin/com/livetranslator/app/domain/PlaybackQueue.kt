package com.livetranslator.app.domain

data class SpeechChunk(
    val utteranceId: Long,
    val sequence: Int,
    val text: String,
    val languageTag: String,
    val sink: SpeakerSink,
    val speaker: ConversationTurn,
    val createdAtMs: Long,
    val catchUp: Boolean = false,
)

data class InterruptResult(
    val interrupted: SpeechChunk?,
    val dropped: List<SpeechChunk>,
    val catchUp: SpeechChunk?,
)

class PlaybackQueue(
    private val maxPending: Int = 2,
) {
    private val pending = ArrayDeque<SpeechChunk>()
    var current: SpeechChunk? = null
        private set
    private var lastInterrupted: SpeechChunk? = null

    val pendingCount: Int get() = pending.size

    @Synchronized
    fun snapshot(): List<SpeechChunk> = listOfNotNull(current) + pending

    @Synchronized
    fun enqueue(chunk: SpeechChunk): List<SpeechChunk> {
        val dropped = mutableListOf<SpeechChunk>()
        val stale = pending.filter { it.utteranceId < chunk.utteranceId && !it.catchUp }
        pending.removeAll(stale.toSet())
        dropped += stale
        pending.addLast(chunk)
        while (pending.size > maxPending) {
            dropped += pending.removeFirst()
        }
        return dropped
    }

    @Synchronized
    fun poll(): SpeechChunk? {
        if (current != null) return current
        current = pending.removeFirstOrNull()
        return current
    }

    @Synchronized
    fun completeCurrent() {
        current = null
    }

    @Synchronized
    fun dropOlderThan(utteranceId: Long): List<SpeechChunk> {
        val dropped = mutableListOf<SpeechChunk>()
        val currentChunk = current
        if (currentChunk != null && currentChunk.utteranceId < utteranceId) {
            dropped += currentChunk
            current = null
        }
        val stale = pending.filter { it.utteranceId < utteranceId }
        pending.removeAll(stale.toSet())
        dropped += stale
        return dropped
    }

    @Synchronized
    fun interrupt(nowMs: Long): InterruptResult {
        val interrupted = current
        val dropped = pending.toList()
        pending.clear()
        current = null
        lastInterrupted = interrupted
        val catchUp = interrupted?.takeIf { it.text.isNotBlank() }?.copy(
            sequence = 0,
            createdAtMs = nowMs,
            catchUp = true,
            text = shorten(interrupted.text),
        )
        return InterruptResult(interrupted, dropped, catchUp)
    }

    @Synchronized
    fun offerCatchUp(chunk: SpeechChunk?): List<SpeechChunk> {
        if (chunk == null) return emptyList()
        if (pending.any { it.utteranceId > chunk.utteranceId }) return listOf(chunk)
        return enqueue(chunk)
    }

    @Synchronized
    fun clear() {
        pending.clear()
        current = null
        lastInterrupted = null
    }

    private fun shorten(text: String): String {
        val clauses = ClauseSplitter.split(text, maxWords = 8)
        return clauses.lastOrNull() ?: text
    }
}
