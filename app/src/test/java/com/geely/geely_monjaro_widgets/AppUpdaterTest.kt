package com.geely.geely_monjaro_widgets

import com.geely.geely_monjaro_widgets.core.AppUpdater
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream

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

    @Test
    fun rebootIsOfferedOncePerInstallAndOnlyUntilReboot() {
        assertTrue(AppUpdater.isRebootNeeded(installedAt = 200, skippedInstall = 0, bootedAt = 100))
        assertTrue(AppUpdater.isRebootNeeded(installedAt = 200, skippedInstall = 50, bootedAt = 100))
        assertFalse(AppUpdater.isRebootNeeded(installedAt = 200, skippedInstall = 200, bootedAt = 100))
        assertFalse(AppUpdater.isRebootNeeded(installedAt = 200, skippedInstall = 0, bootedAt = 300))
    }

    @Test
    fun moduleStatusTellsVersionMissingModuleAndNoRoot() {
        assertEquals(
            "Установлена версия модуля: 1.2",
            AppUpdater.describeModule("id=monjaro_psd_widgets_overlay\nversion=1.2\nversionCode=3\n"),
        )
        assertEquals("Модуль не установлен", AppUpdater.describeModule(""))
        assertEquals("Нет root-доступа. Проверьте версию модуля в Magisk.", AppUpdater.describeModule(null))
        assertEquals("Проверьте версию модуля в Magisk.", AppUpdater.describeModule("versionCode=3"))
    }

    @Test
    fun moduleVersionIsReadFromModuleProp() {
        assertEquals("1.5.1", AppUpdater.moduleVersion("id=oneOS_Hvac\nversion=1.5.1\r\nversionCode=10501\n"))
        assertEquals(null, AppUpdater.moduleVersion(""))
        assertEquals(null, AppUpdater.moduleVersion(null))
    }

    @Test
    fun copyReportsEachPercentOnceAndKeepsData() {
        val data = ByteArray(1_000_000) { it.toByte() }
        val output = ByteArrayOutputStream()
        val percents = mutableListOf<Int>()
        AppUpdater.copy(data.inputStream(), output, data.size.toLong()) { percents += it }
        assertArrayEquals(data, output.toByteArray())
        assertEquals(percents.distinct().sorted(), percents)
        assertEquals(100, percents.last())
    }

    @Test
    fun copyWithUnknownSizeReportsNothing() {
        val output = ByteArrayOutputStream()
        AppUpdater.copy(ByteArray(10).inputStream(), output, total = -1) { fail("размер неизвестен") }
        assertEquals(10, output.size())
    }

    @Test
    fun secondInstallIsRefusedWhileFirstIsRunning() {
        var second: String? = null
        assertEquals(null, AppUpdater.exclusive { second = AppUpdater.exclusive { null }; null })
        assertEquals("Установка уже идёт", second)
        assertEquals("Ошибка: сбой", AppUpdater.exclusive { throw IllegalStateException("сбой") })
        assertEquals(null, AppUpdater.exclusive { null })
    }

    @Test
    fun moduleErrorShowsMagiskReasonAndBlamesRootOnlyWhenRefused() {
        val prefix = "Не удалось установить модуль: "
        assertEquals("${prefix}нет root-доступа Magisk", AppUpdater.moduleError(null))
        assertEquals("${prefix}нет root-доступа Magisk", AppUpdater.moduleError("Permission denied\n"))
        assertEquals("${prefix}прошивка сверяет подписи", AppUpdater.moduleError("- Extracting\n! прошивка сверяет подписи\n\n"))
    }
}
