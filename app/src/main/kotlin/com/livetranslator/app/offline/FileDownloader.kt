package com.livetranslator.app.offline

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object FileDownloader {
    fun download(url: String, destination: File, onBytes: (Long, Long) -> Unit) {
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        var current = url
        var connection = open(current)
        var redirects = 0
        while (connection.responseCode in 300..399 && redirects < 8) {
            val next = connection.getHeaderField("Location") ?: break
            connection.disconnect()
            current = URL(URL(current), next).toString()
            connection = open(current)
            redirects++
        }
        val code = connection.responseCode
        val type = connection.contentType.orEmpty()
        if (code !in 200..299 || type.contains("text/html", ignoreCase = true)) {
            connection.disconnect()
            error("Download failed ($code) for ${destination.name}.")
        }
        val total = connection.contentLengthLong
        connection.inputStream.use { input ->
            partial.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                var lastNotice = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    if (copied - lastNotice >= 2_000_000 || (total > 0 && copied == total)) {
                        onBytes(copied, total)
                        lastNotice = copied
                    }
                }
                if (copied != lastNotice) onBytes(copied, total)
            }
        }
        connection.disconnect()
        if (partial.length() < 32) {
            partial.delete()
            error("Download failed for ${destination.name}.")
        }
        if (destination.exists()) destination.delete()
        if (!partial.renameTo(destination)) {
            partial.copyTo(destination, overwrite = true)
            partial.delete()
        }
    }

    private fun open(url: String): HttpURLConnection {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 30_000
            readTimeout = 0
            setRequestProperty("User-Agent", "LiveTranslator/1.3")
            setRequestProperty("Accept", "*/*")
        }
        connection.connect()
        return connection
    }
}
