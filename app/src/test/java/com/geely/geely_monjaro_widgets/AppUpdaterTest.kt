package com.geely.geely_monjaro_widgets

import com.geely.geely_monjaro_widgets.core.AppUpdater
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun newerVersionIsDetectedAcrossTagFormats() {
        assertTrue(AppUpdater.isNewer("v1.3.1", "1.3.0"))
        assertTrue(AppUpdater.isNewer("v1.4", "1.3.9"))
        assertTrue(AppUpdater.isNewer("v1.10.0", "1.9.0"))
        assertTrue(AppUpdater.isNewer("release-2.0", "1.3.0"))
    }

    @Test
    fun sameOrOlderVersionIsNotNewer() {
        assertFalse(AppUpdater.isNewer("v1.3.0", "1.3.0"))
        assertFalse(AppUpdater.isNewer("release-1.2", "1.2.0"))
        assertFalse(AppUpdater.isNewer("v1.2.9", "1.3.0"))
        assertFalse(AppUpdater.isNewer("latest", "1.3.0"))
    }
}
