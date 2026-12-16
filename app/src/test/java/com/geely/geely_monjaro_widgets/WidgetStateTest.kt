package com.geely.geely_monjaro_widgets

import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.widget.climate.AirConditionerWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.DriverSeatHeatWidgetProvider
import com.geely.geely_monjaro_widgets.widget.trunk.TrunkWidgetProvider
import com.geely.os.car.GlyCarSensorWatcher
import com.geely.os.car.GlyCarValueWatcher
import com.geely.os.car.IGlyCar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Состояние кнопок, общее для виджетов и экрана приложения. */
class WidgetStateTest {

    @Test
    fun climateLooksOffWhileIgnitionIsOff() {
        val car = FakeCar(
            CarProperties.AC to 1,
            CarProperties.SEAT_HEATING to (CarProperties.SEAT_HEATING or 3),
        )
        car.ignition = 0x200105 // ON
        assertTrue(AirConditionerWidgetProvider().isOn(car))
        assertEquals(3, DriverSeatHeatWidgetProvider().level(car))

        car.ignition = 0x200101 // LOCK
        assertFalse(AirConditionerWidgetProvider().isOn(car))
        assertEquals(0, DriverSeatHeatWidgetProvider().level(car))
    }

    @Test
    fun trunkPausedWhileClosingOpensOnceThenClosesAgain() {
        fun press(state: Int) = TrunkWidgetProvider.commandFor(state)
        assertEquals(CarProperties.TRUNK_PAUSE, press(CarProperties.TRUNK_STATE_MOVE_DOWN))
        assertEquals(CarProperties.TRUNK_OPEN, press(CarProperties.TRUNK_STATE_HALF_CLOSE))
        assertEquals(CarProperties.TRUNK_CLOSE, press(CarProperties.TRUNK_STATE_HALF_CLOSE))

        assertEquals(CarProperties.TRUNK_PAUSE, press(CarProperties.TRUNK_STATE_MOVE_UP))
        assertEquals(CarProperties.TRUNK_CLOSE, press(CarProperties.TRUNK_STATE_HALF_CLOSE))
    }

    private class FakeCar(vararg values: Pair<Int, Int>) : IGlyCar {
        private val values = values.toMap()
        var ignition = 0

        override fun isConnected() = true
        override fun getIntProperty(propertyId: Int, areaId: Int) = values[propertyId] ?: CarProperties.FUNCTION_VALUE_UNAVAILABLE
        override fun getIntProperty(propertyId: Int) = getIntProperty(propertyId, 0)
        override fun setIntProperty(propertyId: Int, areaId: Int, value: Int) = false
        override fun setIntProperty(propertyId: Int, value: Int) = false
        override fun getSensorValue(sensorType: Int) = 0f
        override fun getSensorEvent(sensorType: Int) =
            if (sensorType == CarProperties.SENSOR_IGNITION) ignition else 0x201401 // режим NORMAL
        override fun sensorStatus(sensorType: Int) = "active"
        override fun supportStatus(propertyId: Int) = "active"
        override fun supportStatus(propertyId: Int, areaId: Int) = "active"
        override fun registerValueWatcher(propertyIds: IntArray, watcher: GlyCarValueWatcher) = true
        override fun unregisterValueWatcher(watcher: GlyCarValueWatcher) = Unit
        override fun registerSensorWatcher(sensorTypes: IntArray, watcher: GlyCarSensorWatcher) = true
        override fun unregisterSensorWatcher(watcher: GlyCarSensorWatcher) = Unit
    }
}
