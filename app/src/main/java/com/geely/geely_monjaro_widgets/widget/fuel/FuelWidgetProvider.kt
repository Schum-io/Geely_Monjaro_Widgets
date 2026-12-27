package com.geely.geely_monjaro_widgets.widget.fuel

import android.content.Context
import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.RemoteViews
import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.FuelConfig
import com.geely.geely_monjaro_widgets.core.InfoCarWidgetProvider
import com.geely.os.car.IGlyCar

/** Виджет уровня топлива: проценты машины и литры, посчитанные по [FuelConfig]. Мало топлива — красный. */
class FuelWidgetProvider : InfoCarWidgetProvider() {
    override val layoutRes = R.layout.widget_fuel
    override val actionName = "com.geely.geely_monjaro_widgets.action.FUEL_REFRESH"

    override fun fill(context: Context, car: IGlyCar, views: RemoteViews) {
        val percent = car.getSensorValue(CarProperties.SENSOR_FUEL_PERCENTAGE)
        val text = SpannableString(CarProperties.fuelText(percent, FuelConfig.withReserve(context)))
        var iconTint = Color.TRANSPARENT // прозрачный фильтр оставляет иконке её цвет из темы
        if (CarProperties.isFuelLow(percent)) {
            iconTint = context.getColor(R.color.widget_fuel_low)
            text.setSpan(ForegroundColorSpan(iconTint), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        views.setTextViewText(R.id.fuelPercent, text)
        views.setInt(R.id.fuelIcon, "setColorFilter", iconTint)
    }
}
