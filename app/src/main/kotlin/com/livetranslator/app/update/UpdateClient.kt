package com.livetranslator.app.update

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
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
    const val USER_AGENT = "LiveTranslator/2.1.2"
    private const val MAX_ATTEMPTS = 7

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
        cancelled: () -> Boolean = { false },
    ) {
        destination.parentFile?.mkdirs()
        var lastError: Exception? = null
        repeat(MAX_ATTEMPTS) { attempt ->
            if (cancelled()) throw UpdateCancelledException()
            try {
                downloadOnce(update, destination, onProgress, cancelled)
                if (cancelled()) throw UpdateCancelledException()
                verify(update, destination)
                return
            } catch (error: UpdateCancelledException) {
                throw error
            } catch (error: UpdateDownloadException) {
                if (error.message == UpdateMessages.CHECKSUM || error.message == UpdateMessages.SPACE) {
                    throw error
                }
                lastError = error
            } catch (error: Exception) {
                lastError = error
            }
            if (attempt < MAX_ATTEMPTS - 1) {
                Thread.sleep(UpdateMessages.backoffMs(attempt))
            }
        }
        if (cancelled()) throw UpdateCancelledException()
        throw UpdateDownloadException(UpdateMessages.friendly(lastError))
    }

    fun verify(update: ReleaseUpdate, file: File) {
        if (!file.isFile) throw UpdateDownloadException(UpdateMessages.SIZE)
        if (update.apkSize > 0L && file.length() != update.apkSize) {
            throw UpdateDownloadException(UpdateMessages.SIZE)
        }
        val expected = expectedSha(update.shaUrl)
        val actual = sha256(file)
        if (!actual.equals(expected, ignoreCase = true)) {
            file.delete()
            File(file.parentFile, file.name + ".part").delete()
            throw UpdateDownloadException(UpdateMessages.CHECKSUM)
        }
    }

    fun preparePartial(destination: File, expectedSize: Long): File {
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        if (destination.exists()) {
            val complete = expectedSize > 0L && destination.length() == expectedSize
            if (!complete) {
                if (!partial.exists() || destination.length() > partial.length()) {
                    partial.delete()
                    if (!destination.renameTo(partial)) {
                        destination.copyTo(partial, overwrite = true)
                        destination.delete()
                    }
                } else {
                    destination.delete()
                }
            }
        }
        return partial
    }

    private fun downloadOnce(
        update: ReleaseUpdate,
        destination: File,
        onProgress: (Long, Long) -> Unit,
        cancelled: () -> Boolean,
    ) {
        if (destination.isFile && update.apkSize > 0L && destination.length() == update.apkSize) {
            onProgress(destination.length(), update.apkSize)
            return
        }
        val partial = preparePartial(destination, update.apkSize)
        var offset = if (partial.exists()) partial.length() else 0L
        if (update.apkSize > 0L && offset > update.apkSize) {
            partial.delete()
            offset = 0L
        }
        val connection = open(update.apkUrl, offset)
        try {
            val code = connection.responseCode
            if (code == 416) {
                if (update.apkSize > 0L && partial.length() == update.apkSize) {
                    finishPartial(partial, destination)
                    onProgress(destination.length(), update.apkSize)
                    return
                }
                partial.delete()
                throw UpdateDownloadException(UpdateMessages.INTERRUPTED)
            }
            if (code == 200) {
                offset = 0L
                partial.delete()
            } else if (code != 206 && code !in 200..299) {
                throw UpdateDownloadException(UpdateMessages.SERVER)
            } else if (code == 206 && offset == 0L) {
                // Server honored a range we no longer need; keep writing from the start of this body.
            }
            val total = when {
                update.apkSize > 0L -> update.apkSize
                connection.contentLengthLong > 0L -> offset + connection.contentLengthLong
                else -> -1L
            }
            val free = destination.parentFile?.usableSpace ?: Long.MAX_VALUE
            val remaining = if (total > 0L) (total - offset).coerceAtLeast(0L) else 0L
            if (remaining > 0L && free in 1 until remaining) {
                throw UpdateDownloadException(UpdateMessages.SPACE)
            }
            connection.inputStream.use { input ->
                FileOutputStream(partial, offset > 0L && code == 206).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = offset
                    var lastNotice = 0L
                    while (true) {
                        if (cancelled()) throw UpdateCancelledException()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (copied - lastNotice >= 512_000L) {
                            onProgress(copied, total)
                            lastNotice = copied
                        }
                    }
                    output.fd.sync()
                    onProgress(copied, total)
                    if (total > 0L && copied < total) {
                        throw UpdateDownloadException(UpdateMessages.INTERRUPTED)
                    }
                }
            }
        } catch (error: UpdateDownloadException) {
            throw error
        } catch (error: IOException) {
            throw UpdateDownloadException(UpdateMessages.friendly(error))
        } finally {
            connection.disconnect()
        }
        finishPartial(partial, destination)
    }

    private fun finishPartial(partial: File, destination: File) {
        if (destination.exists()) destination.delete()
        if (!partial.renameTo(destination)) {
            partial.copyTo(destination, overwrite = true)
            partial.delete()
        }
    }

    fun expectedSha(url: String): String {
        var lastError: Exception? = null
        repeat(4) { attempt ->
            try {
                val text = get(url) ?: throw UpdateDownloadException(UpdateMessages.SERVER)
                return UpdateMessages.parseSha256(text)
                    ?: throw UpdateDownloadException(UpdateMessages.SERVER)
            } catch (error: Exception) {
                lastError = error
                if (attempt < 3) Thread.sleep(UpdateMessages.backoffMs(attempt))
            }
        }
        throw UpdateDownloadException(UpdateMessages.friendly(lastError))
    }

    fun sha256(file: File): String {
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

    internal fun open(url: String, offset: Long): HttpURLConnection {
        var current = url
        var redirects = 0
        while (true) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 30_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream, */*")
                if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
            }
            connection.connect()
            if (connection.responseCode in 300..399 && redirects < 8) {
                val next = connection.getHeaderField("Location")
                connection.disconnect()
                if (next.isNullOrBlank()) throw UpdateDownloadException(UpdateMessages.SERVER)
                current = URL(URL(current), next).toString()
                redirects++
                continue
            }
            return connection
        }
    }
}
