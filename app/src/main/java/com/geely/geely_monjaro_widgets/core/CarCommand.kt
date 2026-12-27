package com.geely.geely_monjaro_widgets.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.geely.geely_monjaro_widgets.service.CarStateService
import com.geely.os.car.GlyCar
import com.geely.os.car.IGlyCar

/**
 * Единый путь общения виджетов и экрана приложения с машиной.
 *
 * Платформенный `setFunctionValue` возвращает false и НИЧЕГО не делает, если соединение
 * с ECarX ещё не поднято либо функция сейчас `notavailable` — типичная ситуация после
 * долгой стоянки. Поэтому команду повторяем, пока машина её не примет.
 *
 * Авторитет — именно boolean от записи: перечитывать значение сразу после записи
 * бесполезно, CAN-обмен не успевает и вернётся старое. Окончательную сверку делает
 * watcher в [CarStateService].
 */
object CarCommand {

    private const val TAG = "CarCommand"

    /** 10 × 500мс ≈ 5с. */
    private const val MAX_ATTEMPTS = 10
    private const val RETRY_DELAY_MS = 500L

    /** Команды, которые ещё ждут машину, по кнопкам. Только главный поток. */
    private val waiting = HashMap<String, Runnable>()

    /**
     * Повторяет [action], пока оно не вернёт не-null; null = нет связи либо машина команду
     * не приняла. Первая попытка — сразу, без очереди главного потока. При успехе —
     * [onSuccess]. Новое нажатие той же кнопки [button] отменяет повторы прежнего.
     */
    fun <T : Any> run(
        context: Context,
        button: String,
        action: (IGlyCar) -> T?,
        onSuccess: (T) -> Unit = {},
    ) {
        CarStateService.ensureStarted(context)
        val car = GlyCar.get(context)
        val handler = Handler(Looper.getMainLooper())
        retry(button, { handler.postDelayed(it, RETRY_DELAY_MS) }, { action(car) }, onSuccess)
    }

    internal fun <T : Any> retry(
        button: String,
        postDelayed: (Runnable) -> Unit,
        action: () -> T?,
        onSuccess: (T) -> Unit,
    ) {
        val command = object : Runnable {
            private var attempt = 0

            override fun run() {
                // Кнопку нажали ещё раз: машина, проснувшись, выполнила бы оба нажатия.
                if (waiting[button] !== this) return
                attempt++
                val result = try {
                    action()
                } catch (t: Throwable) {
                    Log.w(TAG, "$button failed on attempt $attempt", t)
                    null
                }
                if (result == null && attempt < MAX_ATTEMPTS) {
                    postDelayed(this)
                    return
                }
                waiting.remove(button)
                if (result == null) {
                    Log.w(TAG, "$button gave up after $attempt attempts")
                } else {
                    Log.i(TAG, "$button accepted on attempt $attempt")
                    onSuccess(result)
                }
            }
        }
        waiting[button] = command
        command.run()
    }

    /** Чтение состояния через общее подключение процесса. */
    fun read(context: Context, block: (IGlyCar) -> Unit) {
        try {
            block(GlyCar.get(context))
        } catch (t: Throwable) {
            Log.w(TAG, "read failed", t)
        }
    }
}
