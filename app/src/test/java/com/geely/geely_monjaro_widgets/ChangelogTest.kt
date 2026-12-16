package com.geely.geely_monjaro_widgets

import com.geely.geely_monjaro_widgets.core.Changelog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChangelogTest {
    @Test
    fun splitsVersionsAndSkipsIntro() {
        val versions = Changelog.parse("# Changelog\n\nВступление.\n\n## 1.1.0\n\nНовое.\n\n## 1.0.0\n\nПервый релиз.\n")
        assertEquals(
            listOf(Changelog.Version("1.1.0", "Новое."), Changelog.Version("1.0.0", "Первый релиз.")),
            versions,
        )
    }

    @Test
    fun joinsWrappedLinesAndKeepsParagraphsAndLists() {
        assertEquals(
            "Виджеты\n\nПервая строка и вторая.\n\n• модуль psd\n• второй",
            Changelog.plainText("### Виджеты\r\n\r\nПервая строка\r\nи **вторая**.\r\n\r\n- модуль\r\n  `psd`\r\n- второй\r\n"),
        )
    }

    @Test
    fun everyVersionOfRealChangelogHasText() {
        val versions = Changelog.parse(File("../CHANGELOG.md").readText())
        assertEquals("1.0.0", versions.last().name)
        assertTrue(versions.all { it.name.matches(Regex("""\d+\.\d+\.\d+""")) && it.changes.isNotBlank() })
    }
}
