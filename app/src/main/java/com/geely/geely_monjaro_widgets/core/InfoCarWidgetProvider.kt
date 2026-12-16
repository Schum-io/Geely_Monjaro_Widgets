package com.geely.geely_monjaro_widgets.core

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.service.CarStateService
import com.geely.os.car.IGlyCar

/** Базовый класс виджетов, которые только показывают данные машины. По нажатию перечитывает их. */
abstract class InfoCarWidgetProvider : AppWidgetProvider() {

    protected abstract val layoutRes: Int

    /** Уникальное имя action для PendingIntent данного виджета. */
    protected abstract val actionName: String

    /**
     * Показывает данные машины. Лаунчер может применить [views] поверх прежних, поэтому всё, что
     * зависит от данных, надо задавать каждый раз, в том числе сбрасывать.
     */
    protected abstract fun fill(context: Context, car: IGlyCar, views: RemoteViews)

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
        refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == actionName) refresh(context)
    }

    /** Перечитывает данные и перерисовывает все экземпляры виджета. */
    fun refresh(context: Context) = CarCommand.read(context) { car ->
        val manager = AppWidgetManager.getInstance(context)
        for (id in manager.getAppWidgetIds(ComponentName(context, javaClass))) {
            val views = buildViews(context, id)
            fill(context, car, views)
            manager.updateAppWidget(id, views)
        }
    }

    private fun buildViews(context: Context, appWidgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes)
        views.setOnClickPendingIntent(
            R.id.widgetRoot,
            CarStateService.actionPendingIntent(
                context, appWidgetId, javaClass, actionName, "$actionName/$appWidgetId"
            )
        )
        return views
    }
}
