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

    /** Что показать: id TextView → текст. */
    protected abstract fun texts(car: IGlyCar): Map<Int, String>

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

    private fun refresh(context: Context) = CarCommand.read(context) { car ->
        val texts = texts(car)
        val manager = AppWidgetManager.getInstance(context)
        for (id in manager.getAppWidgetIds(ComponentName(context, javaClass))) {
            val views = buildViews(context, id)
            texts.forEach { (viewId, text) -> views.setTextViewText(viewId, text) }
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
