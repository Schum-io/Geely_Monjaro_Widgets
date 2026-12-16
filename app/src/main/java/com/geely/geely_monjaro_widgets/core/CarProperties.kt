package com.geely.geely_monjaro_widgets.core

import com.geely.os.car.IGlyCar
import kotlin.math.roundToInt

/**
 * Идентификаторы свойств, зон и значений API машины Geely Monjaro.
 */
object CarProperties {

    /**
     * Что платформа возвращает ВМЕСТО реального значения, когда соединения с ECarX нет
     * или функция сейчас `notavailable`. Это «состояние неизвестно», а не «выключено».
     */
    const val FUNCTION_VALUE_UNAVAILABLE = 0xFF

    fun isUnavailable(value: Int): Boolean = value == FUNCTION_VALUE_UNAVAILABLE

    /**
     * Свойства, за изменениями которых следим, чтобы отражать правки из штатного меню.
     * Общий список для фонового сервиса и экрана-хаба.
     */
    val WATCHED_PROPERTIES: IntArray
        get() = intArrayOf(
            WIPER_SERVICE_POSITION,
            TRUNK_STATE,
            SEAT_HEATING,
            SEAT_VENTILATION,
            STEERING_WHEEL_HEATING,
            SEAT_POSITION_RESTORE,
            AIR_CIRCULATION,
            AC,
            DEFROST_REAR,
            HDC_SWITCH,
        )

    /** Сенсоры, за которыми следим: топливо, остаток до ТО и состояния, от которых зависит климат. */
    val WATCHED_SENSORS: IntArray
        get() = intArrayOf(
            SENSOR_FUEL_PERCENTAGE,
            SENSOR_SERVICE_DISTANCE,
            SENSOR_SERVICE_TIME,
            SENSOR_IGNITION,
            SENSOR_CAR_MODE,
        )

    // ───── Дворники ─────
    /** GlyCarPropertyIds.SETTING_FUNC_WINDSCREEN_SERVICE_POSITION */
    const val WIPER_SERVICE_POSITION = 0x200c0100
    const val AREA_FRONT_WIPER = 1

    // ───── Багажник ─────
    /** Командный property: запись = действие. */
    const val TRUNK_COMMAND = 0x21020100
    /** Текущее состояние багажника (только чтение). */
    const val TRUNK_STATE = 0x2c020600
    const val AREA_TRUNK = 0x20000000

    const val TRUNK_OPEN = 1
    const val TRUNK_CLOSE = 0
    /** В штатном API называется DOOR_PAUSE — остановить створку на полпути. */
    const val TRUNK_PAUSE = 0x21020101

    // Значения TRUNK_STATE (сверено с GlyCarPropertyValue штатной прошивки)
    const val TRUNK_STATE_UNKNOWN = 0x2c020601
    const val TRUNK_STATE_FULL_CLOSE = 0x2c020602
    const val TRUNK_STATE_MOVE_UP = 0x2c020603
    const val TRUNK_STATE_MOVE_UP_BREAK = 0x2c020604
    const val TRUNK_STATE_STOP_DURING_OPEN = 0x2c020605
    const val TRUNK_STATE_FULL_OPEN = 0x2c020606
    const val TRUNK_STATE_MOVE_DOWN = 0x2c020607
    const val TRUNK_STATE_MOVE_DOWN_BREAK = 0x2c020608
    const val TRUNK_STATE_STOP_DURING_CLOSE = 0x2c020609
    const val TRUNK_STATE_HALF_CLOSE = 0x2c020610
    const val TRUNK_STATE_STOP_MIN_POSITION = 0x2c020611

    /**
     * Рисовать ли багажник открытым — как карточка штатной панели (setTrunkStatus): закрытым
     * только полностью закрытый и неизвестный (UNKNOWN и сентинел 0xFF); в движении — открыт.
     */
    fun isTrunkOpen(state: Int): Boolean =
        state != TRUNK_STATE_FULL_CLOSE && state != TRUNK_STATE_UNKNOWN && !isUnavailable(state)

    /**
     * Команда по нажатию — таблица штатной панели (TrunkFunctionToggle): в движении — пауза;
     * из полузакрытого — открыть, только если последняя пауза была при закрытии
     * ([pausedWhileClosing]); неизвестное состояние — закрыть.
     */
    fun trunkCommand(state: Int, pausedWhileClosing: Boolean): Int = when (state) {
        TRUNK_STATE_FULL_CLOSE,
        TRUNK_STATE_STOP_DURING_CLOSE,
        TRUNK_STATE_STOP_MIN_POSITION -> TRUNK_OPEN

        TRUNK_STATE_MOVE_UP,
        TRUNK_STATE_MOVE_UP_BREAK,
        TRUNK_STATE_MOVE_DOWN,
        TRUNK_STATE_MOVE_DOWN_BREAK -> TRUNK_PAUSE

        TRUNK_STATE_HALF_CLOSE -> if (pausedWhileClosing) TRUNK_OPEN else TRUNK_CLOSE
        else -> TRUNK_CLOSE
    }

    // ───── Память сидений ─────
    /**
     * Выбор слота + вызов профиля (SETTING_FUNC_SEAT_POSITION_SAVE_AS_RESTORE).
     * Свойство читаемое: возвращает текущий выбранный слот — этим и подсвечиваем кнопку.
     *
     * ⚠️ Рядом есть опасное свойство `SEAT_POSITION_SAVE = 0x2d400100`: запись в него
     * значения 1 ПЕРЕЗАПИСЫВАЕТ выбранный слот текущим положением сиденья (штатная
     * кнопка «Сохранить»). Мы в 0x2d400100 не пишем никогда, иначе затрём профиль.
     */
    const val SEAT_POSITION_RESTORE = 0x2d500600
    const val AREA_SEAT_DRIVER = 0x1
    const val AREA_SEAT_PASSENGER = 0x4

    /**
     * Значения слотов. Штатное приложение (getSeatSavePosition) нумерует кнопки именно
     * так, пропуская SAVE_AS_1 (0x2d500501) — сверено с декомпилом.
     */
    const val SEAT_PROFILE_1 = 0x2d500502
    const val SEAT_PROFILE_2 = 0x2d500503
    const val SEAT_PROFILE_3 = 0x2d500504

    /** Значение профиля по индексу кнопки (0..2). */
    fun seatProfileValue(index: Int): Int = when (index) {
        0 -> SEAT_PROFILE_1
        1 -> SEAT_PROFILE_2
        2 -> SEAT_PROFILE_3
        else -> throw IllegalArgumentException("Unknown seat profile index: $index")
    }

    /**
     * Индекс активного профиля (0..2) по прочитанному значению SEAT_POSITION_RESTORE.
     * Маппинг как в штатном приложении (getSeatSavePositionIndex): профиль 1 и любое
     * неизвестное значение → 0.
     */
    fun seatProfileIndex(value: Int): Int = when (value) {
        SEAT_PROFILE_2 -> 1
        SEAT_PROFILE_3 -> 2
        else -> 0
    }

    // ───── Подогрев / вентиляция сидений ─────
    /**
     * База подогрева/вентиляции. Значение уровня кодируется как `base | level`
     * для уровней 1..3, выключено = 0, AUTO = `base | 0xF`.
     */
    const val SEAT_HEATING = 0x10050200
    const val SEAT_VENTILATION = 0x10050100
    /** Подогрев руля — одна зона (без areaId), кодировка уровней как у сидений. */
    const val STEERING_WHEEL_HEATING = 0x10090100
    // areaId сидений — те же, что у памяти: AREA_SEAT_DRIVER (0x1) / AREA_SEAT_PASSENGER (0x4)

    // ───── Рециркуляция воздуха ─────
    /** Рециркуляция — одна зона (без areaId). */
    const val AIR_CIRCULATION = 0x10030100
    const val CIRCULATION_INNER = 0x10030101   // рециркуляция (закрытый контур)
    const val CIRCULATION_OUTSIDE = 0x10030102 // забор наружного воздуха

    // ───── Кондиционер ─────
    /** HVAC_FUNC_AC — toggle 0/1, без зоны. */
    const val AC = 0x10010300

    // ───── Обогрев заднего стекла ─────
    /** Обогрев заднего стекла — toggle 0/1, без areaId. */
    const val DEFROST_REAR = 0x10040300

    // ───── Помощь при спуске ─────
    /** SETTING_FUNC_HDC_SWITCH — toggle 0/1, без зоны (кнопка штатной панели управления). */
    const val HDC_SWITCH = 0x20060500

    // ───── Готовность функций ─────
    /**
     * Достоверно ли известно, что функция сейчас НЕ работает физически.
     *
     * Признак «работает» — строгий `FunctionStatus == active`: по нему же штатное меню
     * включает свои кнопки. Гейт только на понижение: `null` (статус не прочитался) НЕ
     * блокирует, иначе виджет гаснет там, где на деле всё исправно.
     */
    fun isKnownInactive(status: String?): Boolean =
        status != null && !status.equals("active", ignoreCase = true)

    /** Зажигание и режим машины — сенсоры-события (ISensor.getSensorEvent), не function-value. */
    const val SENSOR_IGNITION = 0x200100
    const val SENSOR_CAR_MODE = 0x201400
    private const val IGNITION_ON = 0x200105
    private const val IGNITION_DRIVING = 0x200107 // ON, START, DRIVING идут подряд
    private const val CAR_MODE_NORMAL = 0x201401
    private const val CAR_MODE_DYNO = 0x201405

    /** `hvacEnable` штатного климата: зажигание ON/START/DRIVING и режим NORMAL/DYNO. */
    fun isHvacEnabled(ignition: Int, carMode: Int): Boolean =
        ignition in IGNITION_ON..IGNITION_DRIVING &&
            (carMode == CAR_MODE_NORMAL || carMode == CAR_MODE_DYNO)

    /** Кнопка климата включена, как в штатном климате: статус active и hvacEnable. */
    fun isClimateEnabled(car: IGlyCar, status: String?): Boolean =
        !isKnownInactive(status) &&
            isHvacEnabled(car.getSensorEvent(SENSOR_IGNITION), car.getSensorEvent(SENSOR_CAR_MODE))

    // ───── Топливо ─────
    /**
     * Остаток топлива в процентах (PA_FuelRemainPerc), как на приборной панели. Машина меряет
     * не весь бак 62 л, а ~55 л: её 0% — «пусто», хотя в баке может оставаться резерв ~7 л.
     * Сенсор литров 0x100600 на Monjaro не читается как float, поэтому литры считаем из процентов.
     */
    const val SENSOR_FUEL_PERCENTAGE = 0x404500
    /** Сколько литров машина укладывает в свои 0→100% [SENSOR_FUEL_PERCENTAGE] (по доливам ~0.55 л/%). */
    const val FUEL_GAUGE_SPAN_L = 55f
    /** Резерв, который остаётся в баке при 0% датчика: 62 − 55 л. */
    const val FUEL_RESERVE_L = 7f
    /** Ниже этого процента топлива мало: 14% — это 8 л без резерва. */
    private const val FUEL_LOW_PERCENT = 15

    /**
     * Литры из процентов машины. [withReserve] — всё топливо в баке (100% = 62 л), иначе только
     * до «пусто» машины (100% = 55 л); выбирается в [FuelConfig].
     * 0 — процентов нет или они вне 0..100 (0 от машины не отличить от «нет данных»).
     */
    fun fuelLiters(percent: Float, withReserve: Boolean): Float {
        if (percent <= 0f || percent > 100f) return 0f
        val liters = percent / 100f * FUEL_GAUGE_SPAN_L
        return if (withReserve) liters + FUEL_RESERVE_L else liters
    }

    fun fuelText(percent: Float, withReserve: Boolean): String {
        val liters = fuelLiters(percent, withReserve)
        return if (liters > 0f) "${percent.roundToInt()}% / ${liters.roundToInt()} л" else "—"
    }

    /** Порог в процентах машины, поэтому от выбранной ёмкости бака не зависит. */
    fun isFuelLow(percent: Float): Boolean = percent > 0f && percent.roundToInt() < FUEL_LOW_PERCENT

    // ───── До ТО ─────
    /** Остаток пробега до ТО, км. */
    const val SENSOR_SERVICE_DISTANCE = 0x403000
    /** Остаток времени до ТО: машина считает дни, но API отдаёт их в часах (дни × 24). */
    const val SENSOR_SERVICE_TIME = 0x403100

    /** Прочерк, если датчик не active: значение тогда — заглушка. Ноль при active — настоящий. */
    fun serviceKmText(status: String?, km: Float): String =
        if (isActive(status)) "${km.roundToInt()} км" else "—"

    fun serviceDaysText(status: String?, hours: Float): String =
        if (isActive(status)) "${(hours / 24f).roundToInt()} дн." else "—"

    private fun isActive(status: String?): Boolean = status.equals("active", ignoreCase = true)

    const val SEAT_LEVEL_MAX = 3

    /** Служебное значение AUTO `база|0xF`, например 0x1005020F. Отображается как OFF. */
    fun isAutoLevel(propertyBase: Int, value: Int): Boolean = value == propertyBase or 0xF

    /** Уровень 0..3 по точному совпадению с `база|1..3`, как в штатном климате; прочее → 0. */
    fun decodeSeatLevel(propertyBase: Int, value: Int): Int =
        (1..SEAT_LEVEL_MAX).firstOrNull { value == propertyBase or it } ?: 0

    /**
     * Уровень после нажатия, как в штатном климате (nextSeatHeatLevel и т.п.): из OFF и AUTO —
     * начало цикла (у руля AUTO → OFF, [autoToOff]), из уровня — следующий, из неизвестного
     * значения (0xFF и пр.) — OFF.
     */
    fun nextLevel(propertyBase: Int, raw: Int, enabled: Set<Int>, autoToOff: Boolean): Int = when {
        raw == 0 -> nextSeatLevel(0, enabled)
        isAutoLevel(propertyBase, raw) -> if (autoToOff) 0 else nextSeatLevel(0, enabled)
        else -> decodeSeatLevel(propertyBase, raw).let { if (it == 0) 0 else nextSeatLevel(it, enabled) }
    }

    /** Кодирует уровень 0..3 в значение свойства для записи (база — id свойства). */
    fun encodeSeatLevel(propertyBase: Int, level: Int): Int =
        if (level <= 0) 0 else propertyBase or (level and 0xF)

    /**
     * Следующий уровень по циклу кнопки. По включённым режимам [enabled] (подмножество
     * {1,2,3}) обход идёт по убыванию, как у штатной кнопки Geely: OFF → max → … → min → OFF.
     * По умолчанию включены все три уровня (штатное поведение OFF→3→2→1→OFF).
     *
     * Если текущий уровень не входит в [enabled] (напр. режим отключили, пока он активен)
     * или набор пуст — следующим будет OFF.
     */
    fun nextSeatLevel(level: Int, enabled: Set<Int> = setOf(1, 2, 3)): Int {
        val order = enabled.filter { it in 1..SEAT_LEVEL_MAX }.sortedDescending()
        if (order.isEmpty()) return 0
        if (level == 0) return order.first()
        val idx = order.indexOf(level)
        if (idx == -1) return 0
        return order.getOrElse(idx + 1) { 0 }
    }
}
