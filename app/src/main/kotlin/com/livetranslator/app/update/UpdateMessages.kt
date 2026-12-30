package com.livetranslator.app.update

import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object UpdateMessages {
    const val INTERRUPTED =
        "The download was interrupted. Tap Retry to continue from where it stopped."
    const val NO_NETWORK =
        "No internet connection. Connect and tap Retry, or download the update in the browser."
    const val TIMEOUT = "The download timed out. Tap Retry to continue."
    const val SPACE = "There is not enough free space for this update."
    const val CHECKSUM = "The downloaded file did not match. Tap Retry to download it again."
    const val SIZE = "The downloaded file was incomplete. Tap Retry to continue."
    const val SERVER =
        "The update server did not send the file. Tap Retry, or download it in the browser."
    const val GENERIC =
        "The update could not be downloaded. Tap Retry, or download it in the browser."
    const val CHECKING = "Checking the download…"
    const val READY = "Ready to install"
    const val WIFI = "Wi-Fi is recommended. The download is large."

    private val known = setOf(
        INTERRUPTED, NO_NETWORK, TIMEOUT, SPACE, CHECKSUM, SIZE, SERVER, GENERIC, CHECKING, READY, WIFI,
    )

    fun friendly(error: Throwable?): String {
        if (error == null) return GENERIC
        if (error is UpdateDownloadException) return error.message ?: GENERIC
        val text = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return when {
            error is UnknownHostException || error.cause is UnknownHostException -> NO_NETWORK
            text.contains("unable to resolve host") || text.contains("network is unreachable") -> NO_NETWORK
            error is SocketTimeoutException || error.cause is SocketTimeoutException -> TIMEOUT
            text.contains("timed out") || text.contains("timeout") -> TIMEOUT
            text.contains("no space") || text.contains("enospc") || text.contains("not enough space") -> SPACE
            error is SocketException || error is ConnectException || error is IOException -> INTERRUPTED
            text.contains("abort") || text.contains("reset") || text.contains("broken pipe") -> INTERRUPTED
            text.contains("unexpected end") || text.contains("connection closed") -> INTERRUPTED
            text.contains("failed (") || text.contains("http") -> SERVER
            else -> GENERIC
        }
    }

    fun isKnown(message: String?): Boolean = message != null && message in known

    fun parseSha256(text: String): String? {
        val token = text.trim().split(Regex("\\s+")).firstOrNull().orEmpty().lowercase()
        return token.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    }

    fun backoffMs(attempt: Int): Long {
        val capped = attempt.coerceIn(0, 5)
        return (1_000L shl capped).coerceAtMost(30_000L)
    }

    fun percent(copied: Long, total: Long): Int {
        if (total <= 0L) return 0
        return ((copied * 100L) / total).toInt().coerceIn(0, 100)
    }

    fun downloadingLabel(copied: Long, total: Long): String {
        return if (total > 0L) "Downloading ${percent(copied, total)}%" else "Downloading…"
    }
}

class UpdateDownloadException(message: String) : Exception(message)

class UpdateCancelledException : Exception("cancelled")
