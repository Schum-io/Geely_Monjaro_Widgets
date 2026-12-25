package com.geely.geely_monjaro_widgets.widget.maintenance

import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.InfoCarWidgetProvider
import com.geely.os.car.IGlyCar

/** Виджет «До ТО»: сколько километров и дней осталось. */
class MaintenanceWidgetProvider : InfoCarWidgetProvider() {
    override val layoutRes = R.layout.widget_maintenance
    override val actionName = "com.geely.geely_monjaro_widgets.action.MAINTENANCE_REFRESH"

    override fun texts(car: IGlyCar) = mapOf(
        R.id.serviceKm to CarProperties.serviceKmText(
            car.sensorStatus(CarProperties.SENSOR_SERVICE_DISTANCE),
            car.getSensorValue(CarProperties.SENSOR_SERVICE_DISTANCE),
        ),
        R.id.serviceDays to CarProperties.serviceDaysText(
            car.sensorStatus(CarProperties.SENSOR_SERVICE_TIME),
            car.getSensorValue(CarProperties.SENSOR_SERVICE_TIME),
        ),
    )
}
