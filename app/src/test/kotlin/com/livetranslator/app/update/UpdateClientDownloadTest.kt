package com.livetranslator.app.update

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

class UpdateClientDownloadTest {
    @Test
    fun resumesAfterADroppedConnectionAndChecksTheHash() {
        val payload = ByteArray(180_000) { index -> (index % 251).toByte() }
        val hash = sha256(payload)
        val hits = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/app.apk") { exchange ->
            val count = hits.incrementAndGet()
            val range = exchange.requestHeaders.getFirst("Range")
            val start = range?.removePrefix("bytes=")?.substringBefore("-")?.toIntOrNull() ?: 0
            if (count == 1) {
                val cut = 40_000
                exchange.sendResponseHeaders(200, cut.toLong())
                exchange.responseBody.use { it.write(payload, 0, cut) }
                return@createContext
            }
            val body = payload.copyOfRange(start, payload.size)
            if (start > 0) {
                exchange.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}")
                exchange.sendResponseHeaders(206, body.size.toLong())
            } else {
                exchange.sendResponseHeaders(200, body.size.toLong())
            }
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/app.apk.sha256") { exchange ->
            val text = "$hash  app.apk\n".toByteArray()
            exchange.sendResponseHeaders(200, text.size.toLong())
            exchange.responseBody.use { it.write(text) }
        }
        server.start()
        val dir = File.createTempFile("update", "dir").apply {
            delete()
            mkdirs()
        }
        try {
            val port = server.address.port
            val update = ReleaseUpdate(
                tag = "v2.1.1",
                notes = "Fixes the update box.",
                apkName = "app.apk",
                apkUrl = "http://127.0.0.1:$port/app.apk",
                shaUrl = "http://127.0.0.1:$port/app.apk.sha256",
                apkSize = payload.size.toLong(),
            )
            val destination = File(dir, "app.apk")
            UpdateClient.download(update, destination, onProgress = { _, _ -> })
            assertTrue(destination.isFile)
            assertEquals(payload.size.toLong(), destination.length())
            assertArrayEquals(payload, destination.readBytes())
            assertTrue(hits.get() >= 2)
        } finally {
            server.stop(0)
            dir.deleteRecursively()
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
