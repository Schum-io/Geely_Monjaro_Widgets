package com.geely.geely_monjaro_widgets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.geely.geely_monjaro_widgets.core.CarCommand
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.CycleLevelWidgetProvider
import com.geely.geely_monjaro_widgets.core.FuelConfig
import com.geely.geely_monjaro_widgets.core.ModeConfig
import com.geely.geely_monjaro_widgets.core.ToggleCarWidgetProvider
import com.geely.geely_monjaro_widgets.service.CarStateService
import com.geely.geely_monjaro_widgets.ui.AboutCard
import com.geely.geely_monjaro_widgets.ui.FunctionCard
import com.geely.geely_monjaro_widgets.ui.ModuleCards
import com.geely.geely_monjaro_widgets.ui.theme.Geely_Monjaro_WidgetsTheme
import com.geely.geely_monjaro_widgets.widget.climate.AirConditionerWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.DriverSeatHeatWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.DriverSeatVentWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.PassengerSeatHeatWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.PassengerSeatVentWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.RearDefrostWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.RecirculationWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.SteeringWheelHeatWidgetProvider
import com.geely.geely_monjaro_widgets.widget.fuel.FuelWidgetProvider
import com.geely.geely_monjaro_widgets.widget.seat.DriverSeatMemoryWidgetProvider
import com.geely.geely_monjaro_widgets.widget.seat.PassengerSeatMemoryWidgetProvider
import com.geely.geely_monjaro_widgets.widget.trunk.TrunkWidgetProvider
import com.geely.geely_monjaro_widgets.widget.wipers.WiperServiceWidgetProvider
import com.geely.os.car.GlyCar
import com.geely.os.car.GlyCarSensorWatcher
import com.geely.os.car.GlyCarValueWatcher
import com.geely.os.car.IGlyCar

/** Переключатель на экране. Состояние и команду берёт у своего виджета, поэтому они не расходятся. */
private class ToggleFunction(
    val title: Int,
    val widget: ToggleCarWidgetProvider,
    val onText: String = "Включён",
    val offText: String = "Выключен",
) {
    var on by mutableStateOf(false)
}

/** То же для функции с уровнями; [modes] — какие уровни участвуют в цикле кнопки. */
private class LevelFunction(val title: Int, val widget: CycleLevelWidgetProvider) {
    var level by mutableStateOf(0)
    var modes by mutableStateOf(emptySet<Int>())
}

/**
 * Экран-хаб управления функциями машины. Дублирует возможности виджетов.
 *
 * Пока экран открыт (onResume..onPause), подписывается на те же свойства, что и
 * фоновый CarStateService, через общее соединение процесса — чтобы правки из штатного
 * меню сразу отражались на экране.
 */
class MainActivity : ComponentActivity() {

    private var car: IGlyCar? = null

    private var connected by mutableStateOf(false)
    private var fuelText by mutableStateOf("—")
    private var fuelWithReserve by mutableStateOf(false)
    private var serviceText by mutableStateOf("—")

    private val wiper = ToggleFunction(R.string.wiper_service_label, WiperServiceWidgetProvider())
    private val levels = listOf(
        LevelFunction(R.string.heat_driver_label, DriverSeatHeatWidgetProvider()),
        LevelFunction(R.string.heat_passenger_label, PassengerSeatHeatWidgetProvider()),
        LevelFunction(R.string.vent_driver_label, DriverSeatVentWidgetProvider()),
        LevelFunction(R.string.vent_passenger_label, PassengerSeatVentWidgetProvider()),
        LevelFunction(R.string.heat_steering_label, SteeringWheelHeatWidgetProvider()),
    )
    private val toggles = listOf(
        ToggleFunction(R.string.recirc_label, RecirculationWidgetProvider(), "Включена", "Выключена"),
        ToggleFunction(R.string.ac_label, AirConditionerWidgetProvider()),
        ToggleFunction(R.string.rear_defrost_label, RearDefrostWidgetProvider()),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CarStateService.ensureStarted(this)
        levels.forEach { it.modes = ModeConfig.enabledLevels(this, it.widget.propertyId, it.widget.areaId) }
        fuelWithReserve = FuelConfig.withReserve(this)
        enableEdgeToEdge()
        setContent {
            Geely_Monjaro_WidgetsTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ControlScreen(Modifier.padding(innerPadding))
                }
            }
        }
    }

    private val valueWatcher = GlyCarValueWatcher { _, _ -> runOnUiThread { readState() } }
    private val sensorWatcher = GlyCarSensorWatcher { _, _ -> runOnUiThread { readState() } }

    override fun onResume() {
        super.onResume()
        if (!GlyCar.isSupported()) return
        val c = GlyCar.get(this)
        car = c
        c.registerValueWatcher(CarProperties.WATCHED_PROPERTIES, valueWatcher)
        c.registerSensorWatcher(CarProperties.WATCHED_SENSORS, sensorWatcher)
        readState()
    }

    override fun onPause() {
        super.onPause()
        car?.unregisterValueWatcher(valueWatcher)
        car?.unregisterSensorWatcher(sensorWatcher)
        car = null
        connected = false
    }

    private fun readState() {
        val c = car ?: return
        connected = c.isConnected
        wiper.on = wiper.widget.isOn(c)
        levels.forEach { it.level = it.widget.level(c) }
        toggles.forEach { it.on = it.widget.isOn(c) }
        fuelText = CarProperties.fuelText(c.getSensorValue(CarProperties.SENSOR_FUEL_PERCENTAGE), fuelWithReserve)
        val km = CarProperties.serviceKmText(
            c.sensorStatus(CarProperties.SENSOR_SERVICE_DISTANCE),
            c.getSensorValue(CarProperties.SENSOR_SERVICE_DISTANCE),
        )
        val days = CarProperties.serviceDaysText(
            c.sensorStatus(CarProperties.SENSOR_SERVICE_TIME),
            c.getSensorValue(CarProperties.SENSOR_SERVICE_TIME),
        )
        serviceText = "$km · $days"
    }

    private fun selectTank(withReserve: Boolean) {
        FuelConfig.setWithReserve(this, withReserve)
        fuelWithReserve = withReserve
        readState()
        FuelWidgetProvider().refresh(this)
    }

    /** Кнопка та же, что у виджета: новое нажатие отменяет повторы прежнего, где бы оно ни было. */
    private fun sendTrunk(command: Int) = CarCommand.run(
        context = this,
        button = TrunkWidgetProvider.ACTION_TOGGLE_TRUNK,
        action = { car ->
            car.setIntProperty(CarProperties.TRUNK_COMMAND, CarProperties.AREA_TRUNK, command).takeIf { it }
        },
    )

    @Composable
    private fun ControlScreen(modifier: Modifier) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = if (connected) "Подключено к машине" else "Нет соединения с машиной",
                style = MaterialTheme.typography.bodySmall,
            )

            ToggleCard(wiper, enabled = connected)

            FunctionCard(title = stringResource(R.string.trunk_label)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { sendTrunk(CarProperties.TRUNK_OPEN) }, enabled = connected) { Text("Открыть") }
                    OutlinedButton(onClick = { sendTrunk(CarProperties.TRUNK_CLOSE) }, enabled = connected) { Text("Закрыть") }
                }
            }

            FunctionCard(title = stringResource(R.string.seat_memory_driver)) {
                ProfileRow(enabled = connected, count = 2) { DriverSeatMemoryWidgetProvider().press(this@MainActivity, it) }
            }
            FunctionCard(title = stringResource(R.string.seat_memory_passenger)) {
                ProfileRow(enabled = connected, count = 3) { PassengerSeatMemoryWidgetProvider().press(this@MainActivity, it) }
            }

            levels.forEach { LevelCard(it, enabled = connected) }
            toggles.forEach { ToggleCard(it, enabled = connected) }

            FunctionCard(title = stringResource(R.string.fuel_label)) {
                Text(fuelText)
                TankChips(fuelWithReserve, ::selectTank)
            }
            FunctionCard(title = stringResource(R.string.maintenance_label)) { Text(serviceText) }

            ModuleCards()
            AboutCard()
        }
    }
}

@Composable
private fun ToggleCard(function: ToggleFunction, enabled: Boolean) {
    val context = LocalContext.current
    FunctionCard(title = stringResource(function.title)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = if (function.on) function.onText else function.offText)
            Switch(
                checked = function.on,
                onCheckedChange = { function.widget.press(context) { on -> function.on = on } },
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun LevelCard(function: LevelFunction, enabled: Boolean) {
    val context = LocalContext.current
    FunctionCard(title = stringResource(function.title)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = if (function.level == 0) "Выключено" else "Уровень ${function.level}")
            Button(
                onClick = { function.widget.press(context) { level -> function.level = level } },
                enabled = enabled,
            ) { Text("Переключить") }
        }
        ModeChips(
            modes = function.modes,
            onModesChange = { modes ->
                ModeConfig.setEnabledLevels(context, function.widget.propertyId, function.widget.areaId, modes)
                function.modes = modes
            },
        )
    }
}

/**
 * Чипы выбора режимов (1/2/3), участвующих в цикле. Нельзя снять последний включённый —
 * хотя бы один режим всегда доступен.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeChips(modes: Set<Int>, onModesChange: (Set<Int>) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "Режимы:", style = MaterialTheme.typography.bodySmall)
        for (levelValue in 1..CarProperties.SEAT_LEVEL_MAX) {
            val selected = levelValue in modes
            FilterChip(
                selected = selected,
                onClick = {
                    val next = if (selected) modes - levelValue else modes + levelValue
                    if (next.isNotEmpty()) onModesChange(next)
                },
                label = { Text("$levelValue") },
            )
        }
    }
}

/** Выбор ёмкости бака, от которой считаются литры, с пояснением. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TankChips(withReserve: Boolean, onSelect: (Boolean) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "Ёмкость бака:", style = MaterialTheme.typography.bodySmall)
        FilterChip(selected = !withReserve, onClick = { onSelect(false) }, label = { Text("55 л") })
        FilterChip(selected = withReserve, onClick = { onSelect(true) }, label = { Text("62 л") })
    }
    Text(text = stringResource(R.string.fuel_tank_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ProfileRow(enabled: Boolean, count: Int, onProfile: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0 until count) {
            Button(onClick = { onProfile(i) }, enabled = enabled) { Text("${i + 1}") }
        }
    }
}
