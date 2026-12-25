package com.geely.geely_monjaro_widgets.core

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.service.CarStateService
import com.geely.os.car.IGlyCar

/**
 * Базовый класс для виджетов-переключателей (одна иконка-кнопка, toggle одного
 * состояния машины). Инкапсулирует шаблон: RemoteViews, PendingIntent, отправку
 * команды через [CarCommand] и обновление иконки.
 *
 * Подкласс задаёт лишь привязку к ресурсам и логику конкретного свойства.
 */
abstract class ToggleCarWidgetProvider : AppWidgetProvider() {

    /** Layout виджета. */
    protected abstract val layoutRes: Int

    /** id иконки-кнопки внутри layout. */
    protected abstract val iconViewId: Int

    /** Уникальное имя action для PendingIntent данного виджета. */
    protected abstract val actionName: String

    /** Включено ли состояние сейчас — по «сырому» значению свойства. */
    protected abstract fun isActive(car: IGlyCar): Boolean

    /**
     * Выполнить переключение, зная текущее состояние [currentlyActive].
     * Возвращает ответ машины: false = команду не приняли, её нужно повторить.
     */
    protected abstract fun toggle(car: IGlyCar, currentlyActive: Boolean): Boolean

    /**
     * Что рисовать сразу после принятой команды, до ответа watcher'а. По умолчанию —
     * противоположное прежнему состоянию.
     */
    protected open fun activeAfterToggle(wasActive: Boolean): Boolean = !wasActive

    /** Ресурс иконки для активного / неактивного состояния. */
    protected abstract fun iconRes(active: Boolean): Int

    /** Круг включённого состояния. */
    protected open val activeCircleRes: Int = R.drawable.climate_circle_on

    /**
     * Доступна ли функция физически прямо сейчас. По умолчанию да; переопределяется
     * там, где машина принимает запись, но эффекта не будет (напр. обогрев стекла на
     * заглушённом двигателе) — иначе виджет «загорится», а функция не отработает.
     */
    protected open fun isAvailable(car: IGlyCar): Boolean = true

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        CarStateService.ensureStarted(context)
        for (appWidgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId, buildViews(context, appWidgetId))
        }
        refreshState(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == actionName) press(context)
    }

    /** Рисовать ли включённым: функция включена и физически работает. */
    fun isOn(car: IGlyCar): Boolean = isAvailable(car) && isActive(car)

    /**
     * Нажатие — из виджета или с экрана приложения. [onAccepted] получает новое состояние,
     * как только машина приняла команду.
     */
    fun press(context: Context, onAccepted: (Boolean) -> Unit = {}) {
        CarCommand.run(
            context = context,
            button = actionName,
            action = { car ->
                val active = isActive(car)
                // Доступность проверяем после записи: на заглушённой машине свойство
                // запись принимает, но физически функция не отработает.
                if (toggle(car, active)) isAvailable(car) && activeAfterToggle(active) else null
            },
            onSuccess = { shown ->
                updateIcon(context, shown)
                onAccepted(shown)
            },
        )
    }

    /** Читает актуальное состояние и обновляет внешний вид виджета. */
    private fun refreshState(context: Context) {
        CarCommand.read(context) { car ->
            updateIcon(context, isOn(car))
        }
    }

    private fun updateIcon(context: Context, active: Boolean) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val thisWidget = ComponentName(context, javaClass)
        val circleRes = if (active) activeCircleRes else R.drawable.climate_circle_off
        for (id in appWidgetManager.getAppWidgetIds(thisWidget)) {
            val views = buildViews(context, id)
            views.setImageViewResource(iconViewId, iconRes(active))
            views.setImageViewResource(R.id.stateCircle, circleRes)
            appWidgetManager.updateAppWidget(id, views)
        }
    }

    private fun buildViews(context: Context, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes)
        views.setOnClickPendingIntent(iconViewId, togglePendingIntent(context, appWidgetId))
        return views
    }

    private fun togglePendingIntent(context: Context, requestCode: Int): PendingIntent =
        CarStateService.actionPendingIntent(
            context,
            requestCode,
            javaClass,
            actionName,
            uniqueTag = "$actionName/$requestCode",
        )
}
