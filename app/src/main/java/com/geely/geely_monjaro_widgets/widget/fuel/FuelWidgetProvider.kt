package com.geely.geely_monjaro_widgets.widget.fuel

import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.InfoCarWidgetProvider
import com.geely.os.car.IGlyCar

/** Виджет уровня топлива: проценты машины и литры в той же шкале. */
class FuelWidgetProvider : InfoCarWidgetProvider() {
    override val layoutRes = R.layout.widget_fuel
    override val actionName = "com.geely.geely_monjaro_widgets.action.FUEL_REFRESH"

    override fun texts(car: IGlyCar) = mapOf(
        R.id.fuelPercent to CarProperties.fuelText(car.getSensorValue(CarProperties.SENSOR_FUEL_PERCENTAGE)),
    )
}
