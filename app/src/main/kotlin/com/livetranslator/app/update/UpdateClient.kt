package com.livetranslator.app.update

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ReleaseUpdate(
    val tag: String,
    val notes: String,
    val apkName: String,
    val apkUrl: String,
    val shaUrl: String,
    val apkSize: Long,
)

object UpdateClient {
    const val LATEST = "https://api.github.com/repos/elibarnes77-web/mika-live-translator/releases/latest"

    fun fetchLatest(): ReleaseUpdate? {
        val body = get(LATEST) ?: return null
        val json = JSONObject(body)
        val tag = json.optString("tag_name")
        val notes = json.optString("body")
        val assets = json.optJSONArray("assets") ?: return null
        var apkName = ""
        var apkUrl = ""
        var apkSize = 0L
        val shaByName = mutableMapOf<String, String>()
        for (index in 0 until assets.length()) {
            val asset = assets.getJSONObject(index)
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            if (name.endsWith(".apk")) {
                apkName = name
                apkUrl = url
                apkSize = asset.optLong("size")
            } else if (name.endsWith(".sha256")) {
                shaByName[name] = url
            }
        }
        if (tag.isBlank() || apkUrl.isBlank()) return null
        val shaUrl = shaByName["$apkName.sha256"] ?: shaByName.values.firstOrNull() ?: return null
        return ReleaseUpdate(tag, notes, apkName, apkUrl, shaUrl, apkSize)
    }

    fun download(
        update: ReleaseUpdate,
        destination: File,
        onProgress: (Long, Long) -> Unit,
    ) {
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        var offset = if (partial.exists()) partial.length() else 0L
        val connection = open(update.apkUrl, offset)
        val code = connection.responseCode
        if (code == 200) {
            offset = 0L
            partial.delete()
        } else if (code != 206 && code !in 200..299) {
            connection.disconnect()
            error("Download failed ($code).")
        }
        val total = when {
            update.apkSize > 0 -> update.apkSize
            connection.contentLengthLong > 0 -> offset + connection.contentLengthLong
            else -> -1L
        }
        connection.inputStream.use { input ->
            java.io.FileOutputStream(partial, offset > 0 && code == 206).use { output ->
                val buffer = ByteArray(64 * 1024)
                var copied = offset
                var lastNotice = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    if (copied - lastNotice >= 1_000_000) {
                        onProgress(copied, total)
                        lastNotice = copied
                    }
                }
                onProgress(copied, total)
            }
        }
        connection.disconnect()
        val expected = expectedSha(update.shaUrl)
        val actual = sha256(partial)
        if (!actual.equals(expected, ignoreCase = true)) {
            partial.delete()
            error("The downloaded update did not match its checksum.")
        }
        if (destination.exists()) destination.delete()
        if (!partial.renameTo(destination)) {
            partial.copyTo(destination, overwrite = true)
            partial.delete()
        }
    }

    private fun expectedSha(url: String): String {
        val text = get(url) ?: error("Could not read the checksum.")
        val token = text.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        if (token.length != 64) error("The checksum file is not a SHA-256 hash.")
        return token.lowercase()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun get(url: String): String? {
        val connection = open(url, 0)
        return try {
            if (connection.responseCode !in 200..299) null
            else connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, offset: Long): HttpURLConnection {
        var current = url
        var redirects = 0
        while (true) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "LiveTranslator/2.0.0")
                setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream, */*")
                if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
            }
            connection.connect()
            if (connection.responseCode in 300..399 && redirects < 8) {
                val next = connection.getHeaderField("Location")
                connection.disconnect()
                if (next.isNullOrBlank()) error("Download redirect failed.")
                current = URL(URL(current), next).toString()
                redirects++
                continue
            }
            return connection
        }
    }
}
