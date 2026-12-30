package com.livetranslator.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionsTest {
    @Test
    fun newerReleaseTagsWin() {
        assertTrue(AppVersions.isNewer("v2.0.1", "2.0.0"))
        assertTrue(AppVersions.isNewer("v2.1.0", "2.0.0"))
        assertTrue(AppVersions.isNewer("v2.1.1", "2.1.0"))
        assertTrue(AppVersions.isNewer("v2.1.2", "2.1.1"))
        assertFalse(AppVersions.isNewer("v2.0.0", "2.0.0"))
        assertFalse(AppVersions.isNewer("v1.5.0", "2.0.0"))
        assertFalse(AppVersions.isNewer("latest", "2.0.0"))
    }
}
