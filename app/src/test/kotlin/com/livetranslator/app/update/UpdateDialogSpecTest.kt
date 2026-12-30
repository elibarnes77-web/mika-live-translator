package com.livetranslator.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDialogSpecTest {
    @Test
    fun upToDateShowsOnlyOk() {
        val spec = UpdateDialogSpec.of(UpdateDialogKind.UP_TO_DATE)
        assertEquals("You have the latest version", spec.title)
        assertEquals(listOf("OK"), spec.buttons)
        assertFalse(spec.showsDownloadButton)
        assertTrue(spec.dismissible)
    }

    @Test
    fun updateAvailableShowsDownloadAndLater() {
        val spec = UpdateDialogSpec.of(UpdateDialogKind.AVAILABLE)
        assertEquals(listOf("Download update", "Later"), spec.buttons)
        assertTrue(spec.showsDownloadButton)
        assertTrue(spec.dismissible)
    }

    @Test
    fun downloadingShowsCancelAndHide() {
        val spec = UpdateDialogSpec.of(UpdateDialogKind.DOWNLOADING)
        assertEquals(listOf("Cancel", "Hide"), spec.buttons)
        assertFalse(spec.showsDownloadButton)
        assertTrue(spec.dismissible)
    }

    @Test
    fun errorShowsRetryBrowserAndClose() {
        val spec = UpdateDialogSpec.of(UpdateDialogKind.ERROR)
        assertEquals(listOf("Retry", "Download in browser", "Close"), spec.buttons)
        assertFalse(spec.showsDownloadButton)
        assertTrue(spec.dismissible)
    }

    @Test
    fun checkingShowsCancel() {
        val spec = UpdateDialogSpec.of(UpdateDialogKind.CHECKING)
        assertEquals(listOf("Cancel"), spec.buttons)
        assertFalse(spec.showsDownloadButton)
        assertTrue(spec.dismissible)
    }

    @Test
    fun readyStateStillHasAnExit() {
        val spec = UpdateDialogSpec.of(UpdateDialogKind.READY)
        assertEquals(listOf("Install update", "Later"), spec.buttons)
        assertTrue(spec.dismissible)
        assertTrue(spec.buttons.isNotEmpty())
    }

    @Test
    fun everyStateHasAnExitAndCanBeDismissed() {
        UpdateDialogKind.entries.forEach { kind ->
            val spec = UpdateDialogSpec.of(kind)
            assertTrue("$kind needs a button", spec.buttons.isNotEmpty())
            assertTrue("$kind must be dismissible", spec.dismissible)
            if (kind == UpdateDialogKind.UP_TO_DATE) {
                assertFalse(spec.buttons.contains("Download update"))
            }
        }
    }

    @Test
    fun startupCheckStaysQuietWhenAlreadyUpToDate() {
        assertFalse(UpdateDialogSpec.showsDialog(manual = false, newer = false))
        assertTrue(UpdateDialogSpec.showsDialog(manual = true, newer = false))
        assertTrue(UpdateDialogSpec.showsDialog(manual = false, newer = true))
        assertTrue(UpdateDialogSpec.showsDialog(manual = true, newer = true))
    }
}
