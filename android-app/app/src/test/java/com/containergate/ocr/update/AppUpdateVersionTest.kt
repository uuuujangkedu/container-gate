package com.containergate.ocr.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateVersionTest {

    @Test
    fun `detects newer semantic versions across staging tags`() {
        assertTrue(AppUpdateManager.isRemoteNewer("1.1.0-staging", "v1.2.0-staging"))
        assertTrue(AppUpdateManager.isRemoteNewer("1.2.0-staging", "v1.10.0-staging"))
        assertTrue(AppUpdateManager.isRemoteNewer("1.2.0-staging", "v1.2.0"))
        assertTrue(AppUpdateManager.isRemoteNewer("1.2.0-staging", "v2.0.0-staging"))
    }

    @Test
    fun `returns false when current version is equal or newer`() {
        assertFalse(AppUpdateManager.isRemoteNewer("1.2.0-staging", "v1.2.0-staging"))
        assertFalse(AppUpdateManager.isRemoteNewer("1.2.0-staging", "v1.1.0-staging"))
        assertFalse(AppUpdateManager.isRemoteNewer("1.2.0", "v1.2.0-staging"))
    }
}
