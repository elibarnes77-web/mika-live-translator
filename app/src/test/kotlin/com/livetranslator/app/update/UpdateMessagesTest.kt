package com.livetranslator.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class UpdateMessagesTest {
    @Test
    fun connectionAbortStaysHumanFriendly() {
        val message = UpdateMessages.friendly(SocketException("Software caused connection abort"))
        assertEquals(UpdateMessages.INTERRUPTED, message)
        assertFalse(message.contains("Software caused connection abort"))
        assertFalse(message.contains("Exception"))
    }

    @Test
    fun timeoutAndOfflineHaveClearCopy() {
        assertEquals(UpdateMessages.TIMEOUT, UpdateMessages.friendly(SocketTimeoutException("timeout")))
        assertEquals(UpdateMessages.NO_NETWORK, UpdateMessages.friendly(UnknownHostException("api.github.com")))
    }

    @Test
    fun checksumFileParsing() {
        val hash = "a".repeat(64)
        assertEquals(hash, UpdateMessages.parseSha256("$hash  LiveTranslator-2.1.1.apk\n"))
        assertEquals(hash, UpdateMessages.parseSha256(hash.uppercase()))
        assertNull(UpdateMessages.parseSha256("not-a-hash"))
    }

    @Test
    fun backoffGrowsThenCaps() {
        assertEquals(1_000L, UpdateMessages.backoffMs(0))
        assertEquals(2_000L, UpdateMessages.backoffMs(1))
        assertEquals(4_000L, UpdateMessages.backoffMs(2))
        assertEquals(30_000L, UpdateMessages.backoffMs(8))
        assertTrue(UpdateMessages.percent(50, 200) == 25)
        assertEquals("Downloading 25%", UpdateMessages.downloadingLabel(50, 200))
    }
}
