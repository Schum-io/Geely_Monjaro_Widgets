package com.geely.geely_monjaro_widgets.widget.drive

import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.ToggleCarWidgetProvider
import com.geely.os.car.IGlyCar

/**
 * Виджет помощи при спуске (HDC), как кнопка штатной панели управления: toggle 0/1
 * без зоны; включённым рисуется, только пока функция доступна (статус active).
 */
class HillDescentWidgetProvider : ToggleCarWidgetProvider() {

    override val layoutRes = R.layout.widget_hill_descent
    override val iconViewId = R.id.hillDescentIcon
    override val actionName = ACTION_TOGGLE_HILL_DESCENT

    override fun isActive(car: IGlyCar): Boolean =
        car.getIntProperty(CarProperties.HDC_SWITCH) == 1

    override fun isAvailable(car: IGlyCar): Boolean =
        !CarProperties.isKnownInactive(car.supportStatus(CarProperties.HDC_SWITCH))

    override fun toggle(car: IGlyCar, currentlyActive: Boolean): Boolean =
        car.setIntProperty(CarProperties.HDC_SWITCH, if (currentlyActive) 0 else 1)

    override fun iconRes(active: Boolean): Int = R.drawable.ic_hill_descent

    companion object {
        private const val ACTION_TOGGLE_HILL_DESCENT =
            "com.geely.geely_monjaro_widgets.action.TOGGLE_HILL_DESCENT"
    }
}
