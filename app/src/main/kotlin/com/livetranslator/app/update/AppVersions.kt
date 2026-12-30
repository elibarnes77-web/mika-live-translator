package com.livetranslator.app.update

object AppVersions {
    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun isNewer(remoteTag: String, localVersion: String): Boolean {
        val remote = parts(remoteTag) ?: return false
        val local = parts(localVersion) ?: return false
        val width = maxOf(remote.size, local.size)
        for (index in 0 until width) {
            val left = remote.getOrElse(index) { 0 }
            val right = local.getOrElse(index) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    private fun parts(raw: String): List<Int>? {
        val cleaned = normalize(raw)
        if (cleaned.isBlank()) return null
        val bits = cleaned.split('.')
        if (bits.isEmpty() || bits.any { it.isEmpty() || it.any { ch -> !ch.isDigit() } }) return null
        return bits.map { it.toInt() }
    }
}
