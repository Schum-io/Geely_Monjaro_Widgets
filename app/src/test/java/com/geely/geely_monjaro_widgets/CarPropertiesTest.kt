package com.geely.geely_monjaro_widgets

import com.geely.geely_monjaro_widgets.core.CarProperties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarPropertiesTest {

    @Test
    fun trunk_closed_look_only_for_full_close_and_unknown() {
        assertTrue(CarProperties.isTrunkOpen(CarProperties.TRUNK_STATE_FULL_OPEN))
        assertTrue(CarProperties.isTrunkOpen(CarProperties.TRUNK_STATE_MOVE_UP))
        assertTrue(CarProperties.isTrunkOpen(CarProperties.TRUNK_STATE_MOVE_DOWN))
        assertTrue(CarProperties.isTrunkOpen(CarProperties.TRUNK_STATE_HALF_CLOSE))
        assertFalse(CarProperties.isTrunkOpen(CarProperties.TRUNK_STATE_FULL_CLOSE))
        assertFalse(CarProperties.isTrunkOpen(CarProperties.TRUNK_STATE_UNKNOWN))
        assertFalse(CarProperties.isTrunkOpen(0xFF))
    }

    @Test
    fun trunk_command_follows_stock_control_board_table() {
        val open = CarProperties.TRUNK_OPEN
        val close = CarProperties.TRUNK_CLOSE
        val pause = CarProperties.TRUNK_PAUSE
        val expected = mapOf(
            CarProperties.TRUNK_STATE_FULL_CLOSE to open,
            CarProperties.TRUNK_STATE_STOP_DURING_CLOSE to open,
            CarProperties.TRUNK_STATE_STOP_MIN_POSITION to open,
            CarProperties.TRUNK_STATE_MOVE_UP to pause,
            CarProperties.TRUNK_STATE_MOVE_UP_BREAK to pause,
            CarProperties.TRUNK_STATE_MOVE_DOWN to pause,
            CarProperties.TRUNK_STATE_MOVE_DOWN_BREAK to pause,
            CarProperties.TRUNK_STATE_FULL_OPEN to close,
            CarProperties.TRUNK_STATE_STOP_DURING_OPEN to close,
            CarProperties.TRUNK_STATE_UNKNOWN to close,
            0xFF to close,
        )
        for ((state, command) in expected) {
            assertEquals("state ${Integer.toHexString(state)}", command, CarProperties.trunkCommand(state, false))
        }
        assertEquals(close, CarProperties.trunkCommand(CarProperties.TRUNK_STATE_HALF_CLOSE, false))
        assertEquals(open, CarProperties.trunkCommand(CarProperties.TRUNK_STATE_HALF_CLOSE, true))
    }

    @Test
    fun hvac_enabled_needs_ignition_on_and_normal_mode() {
        assertTrue(CarProperties.isHvacEnabled(0x200105, 0x201401))
        assertTrue(CarProperties.isHvacEnabled(0x200107, 0x201405))
        assertFalse(CarProperties.isHvacEnabled(0x200104, 0x201401))
        assertFalse(CarProperties.isHvacEnabled(0x200105, 0x201402))
        assertFalse(CarProperties.isHvacEnabled(0, 0))
    }

    @Test
    fun seat_profile_values_map_by_index() {
        assertEquals(CarProperties.SEAT_PROFILE_1, CarProperties.seatProfileValue(0))
        assertEquals(CarProperties.SEAT_PROFILE_2, CarProperties.seatProfileValue(1))
        assertEquals(CarProperties.SEAT_PROFILE_3, CarProperties.seatProfileValue(2))
    }

    @Test(expected = IllegalArgumentException::class)
    fun seat_profile_value_rejects_unknown_index() {
        CarProperties.seatProfileValue(3)
    }

    @Test
    fun seat_level_cycle_is_off_3_2_1_off() {
        assertEquals(3, CarProperties.nextSeatLevel(0))
        assertEquals(2, CarProperties.nextSeatLevel(3))
        assertEquals(1, CarProperties.nextSeatLevel(2))
        assertEquals(0, CarProperties.nextSeatLevel(1))
    }

    @Test
    fun cycle_with_only_level_3_is_off_3_off() {
        val enabled = setOf(3)
        assertEquals(3, CarProperties.nextSeatLevel(0, enabled))
        assertEquals(0, CarProperties.nextSeatLevel(3, enabled))
    }

    @Test
    fun cycle_with_levels_3_and_1_is_off_3_1_off() {
        val enabled = setOf(3, 1)
        assertEquals(3, CarProperties.nextSeatLevel(0, enabled))
        assertEquals(1, CarProperties.nextSeatLevel(3, enabled))
        assertEquals(0, CarProperties.nextSeatLevel(1, enabled))
    }

    @Test
    fun cycle_with_only_level_2_is_off_2_off() {
        val enabled = setOf(2)
        assertEquals(2, CarProperties.nextSeatLevel(0, enabled))
        assertEquals(0, CarProperties.nextSeatLevel(2, enabled))
    }

    @Test
    fun cycle_with_all_levels_is_off_3_2_1_off() {
        val enabled = setOf(1, 2, 3)
        assertEquals(3, CarProperties.nextSeatLevel(0, enabled))
        assertEquals(2, CarProperties.nextSeatLevel(3, enabled))
        assertEquals(1, CarProperties.nextSeatLevel(2, enabled))
        assertEquals(0, CarProperties.nextSeatLevel(1, enabled))
    }

    @Test
    fun cycle_with_empty_set_always_off() {
        val enabled = emptySet<Int>()
        assertEquals(0, CarProperties.nextSeatLevel(0, enabled))
        assertEquals(0, CarProperties.nextSeatLevel(3, enabled))
        assertEquals(0, CarProperties.nextSeatLevel(1, enabled))
    }

    @Test
    fun cycle_when_current_level_not_enabled_goes_off() {
        // Режим 2 был активен, но 2 отключили (включён только 3) → следующий OFF.
        assertEquals(0, CarProperties.nextSeatLevel(2, setOf(3)))
    }

    @Test
    fun seat_level_encode_matches_reversed_values() {
        // Подогрев
        assertEquals(0x0, CarProperties.encodeSeatLevel(CarProperties.SEAT_HEATING, 0))
        assertEquals(0x10050201, CarProperties.encodeSeatLevel(CarProperties.SEAT_HEATING, 1))
        assertEquals(0x10050202, CarProperties.encodeSeatLevel(CarProperties.SEAT_HEATING, 2))
        assertEquals(0x10050203, CarProperties.encodeSeatLevel(CarProperties.SEAT_HEATING, 3))
        // Вентиляция
        assertEquals(0x10050101, CarProperties.encodeSeatLevel(CarProperties.SEAT_VENTILATION, 1))
        assertEquals(0x10050103, CarProperties.encodeSeatLevel(CarProperties.SEAT_VENTILATION, 3))
    }

    @Test
    fun seat_level_decode_is_exact_match() {
        val heat = CarProperties.SEAT_HEATING
        assertEquals(0, CarProperties.decodeSeatLevel(heat, 0x0))
        assertEquals(1, CarProperties.decodeSeatLevel(heat, 0x10050201))
        assertEquals(3, CarProperties.decodeSeatLevel(heat, 0x10050203))
        assertEquals(2, CarProperties.decodeSeatLevel(CarProperties.SEAT_VENTILATION, 0x10050102))
        // auto, 0xFF и значения чужого свойства → 0
        assertEquals(0, CarProperties.decodeSeatLevel(heat, 0x1005020f))
        assertEquals(0, CarProperties.decodeSeatLevel(heat, 0xFF))
        assertEquals(0, CarProperties.decodeSeatLevel(heat, 0x10050102))
    }

    @Test
    fun next_level_matches_stock_climate() {
        val heat = CarProperties.SEAT_HEATING
        val all = setOf(1, 2, 3)
        assertEquals(3, CarProperties.nextLevel(heat, 0, all, autoToOff = false))
        assertEquals(2, CarProperties.nextLevel(heat, 0x10050203, all, autoToOff = false))
        assertEquals(0, CarProperties.nextLevel(heat, 0x10050201, all, autoToOff = false))
        // AUTO: сиденье → начало цикла, руль → OFF
        assertEquals(3, CarProperties.nextLevel(heat, 0x1005020f, all, autoToOff = false))
        val wheel = CarProperties.STEERING_WHEEL_HEATING
        assertEquals(0, CarProperties.nextLevel(wheel, 0x1009010f, all, autoToOff = true))
        // неизвестное значение → OFF
        assertEquals(0, CarProperties.nextLevel(heat, 0xFF, all, autoToOff = false))
    }

    @Test
    fun fuel_liters_without_reserve_share_scale_with_car_percent() {
        assertEquals(8.25f, CarProperties.fuelLiters(15f, withReserve = false), 0.01f)
        assertEquals(55f, CarProperties.fuelLiters(100f, withReserve = false), 0.01f)
        assertEquals(0.55f, CarProperties.fuelLiters(1f, withReserve = false), 0.01f)
    }

    @Test
    fun fuel_liters_with_reserve_count_whole_tank() {
        assertEquals(35.05f, CarProperties.fuelLiters(51f, withReserve = true), 0.01f)
        assertEquals(62f, CarProperties.fuelLiters(100f, withReserve = true), 0.01f)
    }

    @Test
    fun fuel_text_is_dash_without_valid_percent() {
        for (withReserve in listOf(true, false)) {
            assertEquals("—", CarProperties.fuelText(0f, withReserve))
            assertEquals("—", CarProperties.fuelText(255f, withReserve))
        }
        assertEquals("51% / 28 л", CarProperties.fuelText(51f, withReserve = false))
        assertEquals("51% / 35 л", CarProperties.fuelText(51f, withReserve = true))
    }

    @Test
    fun fuel_is_low_below_15_percent_but_not_without_data() {
        assertEquals("14% / 8 л", CarProperties.fuelText(14f, withReserve = false))
        assertTrue(CarProperties.isFuelLow(14f))
        assertTrue(CarProperties.isFuelLow(1f))
        assertFalse(CarProperties.isFuelLow(15f))
        assertFalse(CarProperties.isFuelLow(0f))
        assertFalse(CarProperties.isFuelLow(255f))
    }

    @Test
    fun service_texts_show_km_and_days_only_from_active_sensor() {
        assertEquals("1601 км", CarProperties.serviceKmText("active", 1601f))
        assertEquals("90 дн.", CarProperties.serviceDaysText("active", 2160f))
        assertEquals("0 км", CarProperties.serviceKmText("active", 0f))
        assertEquals("—", CarProperties.serviceKmText("notavailable", 100f))
        assertEquals("—", CarProperties.serviceDaysText(null, 0f))
    }
}
