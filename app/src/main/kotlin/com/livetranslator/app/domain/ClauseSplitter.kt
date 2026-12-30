package com.livetranslator.app.domain

object ClauseSplitter {
    private val boundary = Regex("(?<=[.!?…;:])\\s+|(?<=,)\\s+")

    fun split(text: String, maxWords: Int = 10): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val rough = boundary.split(trimmed).map { it.trim() }.filter { it.isNotEmpty() }
        return rough.flatMap { chunk -> wrapLong(chunk, maxWords) }
    }

    fun completedClauses(text: String, isFinal: Boolean, maxWords: Int = 10): Pair<List<String>, String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList<String>() to ""
        if (isFinal) return split(trimmed, maxWords) to ""

        val lastBreak = trimmed.indexOfLast { it in ".!?…;:," }
        if (lastBreak < 0) {
            val words = trimmed.split(Regex("\\s+"))
            if (words.size <= maxWords) return emptyList<String>() to trimmed
            val ready = wrapLong(words.dropLast(2).joinToString(" "), maxWords)
            val rest = words.takeLast(2).joinToString(" ")
            return ready to rest
        }
        val readyText = trimmed.substring(0, lastBreak + 1).trim()
        val rest = trimmed.substring(lastBreak + 1).trim()
        return split(readyText, maxWords) to rest
    }

    private fun wrapLong(chunk: String, maxWords: Int): List<String> {
        val words = chunk.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size <= maxWords) return listOf(chunk)
        return words.chunked(maxWords).map { it.joinToString(" ") }
    }
}
