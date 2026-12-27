package com.geely.geely_monjaro_widgets

import com.geely.geely_monjaro_widgets.core.CarCommand
import org.junit.Assert.assertEquals
import org.junit.Test

class CarCommandTest {

    private val delayed = ArrayDeque<Runnable>()
    private val done = mutableListOf<String>()

    /** Нажатие кнопки; [accepted] — ответ машины. */
    private fun press(button: String, name: String, accepted: () -> Boolean) = CarCommand.retry(
        button = button,
        postDelayed = delayed::add,
        action = { if (accepted()) name else null },
        onSuccess = { done += it },
    )

    private fun runDelayed() {
        while (delayed.isNotEmpty()) delayed.removeFirst().run()
    }

    @Test
    fun secondPressOfSameButtonReplacesPendingOne() {
        var awake = false
        press("ac", "first") { awake }
        press("ac", "second") { awake }
        awake = true
        runDelayed()
        assertEquals(listOf("second"), done)
    }

    @Test
    fun differentButtonsDoNotCancelEachOther() {
        var awake = false
        press("ac", "ac") { awake }
        press("trunk", "trunk") { awake }
        awake = true
        runDelayed()
        assertEquals(listOf("ac", "trunk"), done)
    }

    @Test
    fun refusedCommandStopsAfterTenAttempts() {
        var attempts = 0
        press("ac", "ac") { attempts++; false }
        runDelayed()
        assertEquals(10, attempts)
        assertEquals(emptyList<String>(), done)
    }
}
