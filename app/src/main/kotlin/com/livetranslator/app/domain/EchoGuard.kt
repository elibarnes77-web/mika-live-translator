package com.livetranslator.app.domain

object EchoGuard {
    fun looksLikeSelfSpeech(heard: String, recentlySpoken: List<String>): Boolean {
        val incoming = tokens(heard)
        if (incoming.isEmpty()) return false
        return recentlySpoken.any { spoken ->
            val outgoing = tokens(spoken)
            if (outgoing.isEmpty()) return@any false
            val overlap = incoming.count { it in outgoing }.toFloat() / incoming.size
            overlap >= 0.72f || spoken.contains(heard, ignoreCase = true)
        }
    }

    fun tokens(text: String): Set<String> =
        fold(text)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length > 1 }
            .toSet()

    private fun fold(text: String): String {
        val normalized = java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{M}+"), "")
    }
}
