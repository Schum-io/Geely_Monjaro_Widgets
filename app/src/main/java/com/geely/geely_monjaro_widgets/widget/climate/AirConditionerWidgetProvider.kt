package com.geely.geely_monjaro_widgets.widget.climate

import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.ToggleCarWidgetProvider
import com.geely.os.car.IGlyCar

/**
 * Виджет кондиционера A/C (toggle 0/1). Свойство без зоны.
 * Иконка одна на оба состояния, состояние показывает цвет круга.
 */
class AirConditionerWidgetProvider : ToggleCarWidgetProvider() {

    override val layoutRes = R.layout.widget_ac
    override val iconViewId = R.id.acIcon
    override val actionName = ACTION_TOGGLE_AC
    override val activeCircleRes = R.drawable.climate_circle_on_vent // голубой, как у вентиляции

    override fun isActive(car: IGlyCar): Boolean =
        car.getIntProperty(CarProperties.AC) == 1

    override fun isAvailable(car: IGlyCar): Boolean =
        CarProperties.isClimateEnabled(car, car.supportStatus(CarProperties.AC))

    override fun toggle(car: IGlyCar, currentlyActive: Boolean): Boolean =
        car.setIntProperty(CarProperties.AC, if (currentlyActive) 0 else 1)

    override fun iconRes(active: Boolean): Int = R.drawable.ic_ac

    companion object {
        private const val ACTION_TOGGLE_AC =
            "com.geely.geely_monjaro_widgets.action.TOGGLE_AC"
    }
}
