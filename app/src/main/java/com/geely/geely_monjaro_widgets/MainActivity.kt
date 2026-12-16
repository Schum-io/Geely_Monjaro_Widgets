package com.geely.geely_monjaro_widgets

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.geely.geely_monjaro_widgets.core.AppUpdater
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.core.ModeConfig
import com.geely.geely_monjaro_widgets.ui.theme.Geely_Monjaro_WidgetsTheme
import com.geely.os.car.GlyCar
import com.geely.os.car.GlyCarSensorWatcher
import com.geely.os.car.GlyCarValueWatcher
import com.geely.os.car.IGlyCar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Экран-хаб управления функциями машины. Дублирует возможности виджетов.
 *
 * Пока экран открыт (onResume..onPause), подписывается на те же свойства, что и
 * фоновый CarStateService, через общее соединение процесса — чтобы правки из штатного
 * меню сразу отражались на экране.
 */
class MainActivity : ComponentActivity() {

    private var car: IGlyCar? = null

    private val connected = mutableStateOf(false)
    private val wiperServiceOn = mutableStateOf(false)
    private val trunkOpen = mutableStateOf(false)
    private val heatDriverLevel = mutableStateOf(0)
    private val heatPassengerLevel = mutableStateOf(0)
    private val ventDriverLevel = mutableStateOf(0)
    private val ventPassengerLevel = mutableStateOf(0)
    private val steeringHeatLevel = mutableStateOf(0)
    // Включённые режимы цикла (1..3) — раздельно на каждое место. По умолчанию все три;
    // реальные значения читаются из ModeConfig в onCreate.
    private val heatDriverModes = mutableStateOf(setOf(1, 2, 3))
    private val heatPassengerModes = mutableStateOf(setOf(1, 2, 3))
    private val ventDriverModes = mutableStateOf(setOf(1, 2, 3))
    private val ventPassengerModes = mutableStateOf(setOf(1, 2, 3))
    private val steeringHeatModes = mutableStateOf(setOf(1, 2, 3))
    private val recircOn = mutableStateOf(false)
    private val rearDefrostOn = mutableStateOf(false)
    private val fuelPercent = mutableStateOf(-1)
    private val fuelLiters = mutableStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.geely.geely_monjaro_widgets.service.CarStateService.ensureStarted(this)
        loadModeConfig()
        enableEdgeToEdge()
        setContent {
            Geely_Monjaro_WidgetsTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ControlScreen(
                        modifier = Modifier.padding(innerPadding),
                        connected = connected.value,
                        wiperServiceOn = wiperServiceOn.value,
                        trunkOpen = trunkOpen.value,
                        onWiperToggle = ::onWiperToggle,
                        onTrunkOpen = { onTrunkSet(open = true) },
                        onTrunkClose = { onTrunkSet(open = false) },
                        onDriverProfile = { applySeatProfile(CarProperties.AREA_SEAT_DRIVER, it) },
                        onPassengerProfile = { applySeatProfile(CarProperties.AREA_SEAT_PASSENGER, it) },
                        heatDriverLevel = heatDriverLevel.value,
                        heatPassengerLevel = heatPassengerLevel.value,
                        ventDriverLevel = ventDriverLevel.value,
                        ventPassengerLevel = ventPassengerLevel.value,
                        onHeatDriver = { cycleClimate(CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_DRIVER, heatDriverLevel) },
                        onHeatPassenger = { cycleClimate(CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_PASSENGER, heatPassengerLevel) },
                        onVentDriver = { cycleClimate(CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_DRIVER, ventDriverLevel) },
                        onVentPassenger = { cycleClimate(CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_PASSENGER, ventPassengerLevel) },
                        heatDriverModes = heatDriverModes.value,
                        heatPassengerModes = heatPassengerModes.value,
                        ventDriverModes = ventDriverModes.value,
                        ventPassengerModes = ventPassengerModes.value,
                        onHeatDriverModes = { updateModes(CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_DRIVER, heatDriverModes, it) },
                        onHeatPassengerModes = { updateModes(CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_PASSENGER, heatPassengerModes, it) },
                        onVentDriverModes = { updateModes(CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_DRIVER, ventDriverModes, it) },
                        onVentPassengerModes = { updateModes(CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_PASSENGER, ventPassengerModes, it) },
                        steeringHeatLevel = steeringHeatLevel.value,
                        onHeatSteering = ::cycleSteeringHeat,
                        steeringHeatModes = steeringHeatModes.value,
                        onSteeringHeatModes = { updateModes(CarProperties.STEERING_WHEEL_HEATING, null, steeringHeatModes, it) },
                        recircOn = recircOn.value,
                        onRecircToggle = ::onRecircToggle,
                        rearDefrostOn = rearDefrostOn.value,
                        onRearDefrostToggle = ::onRearDefrostToggle,
                        fuelPercent = fuelPercent.value,
                        fuelLiters = fuelLiters.value,
                    )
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
        connected.value = false
    }

    private fun readState() {
        val c = car ?: return
        connected.value = c.isConnected
        wiperServiceOn.value =
            c.getIntProperty(CarProperties.WIPER_SERVICE_POSITION, CarProperties.AREA_FRONT_WIPER) == 1
        val state = c.getIntProperty(CarProperties.TRUNK_STATE, CarProperties.AREA_TRUNK)
        trunkOpen.value = CarProperties.isTrunkOpen(state)
        heatDriverLevel.value =
            CarProperties.decodeSeatLevel(CarProperties.SEAT_HEATING, c.getIntProperty(CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_DRIVER))
        heatPassengerLevel.value =
            CarProperties.decodeSeatLevel(CarProperties.SEAT_HEATING, c.getIntProperty(CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_PASSENGER))
        ventDriverLevel.value =
            CarProperties.decodeSeatLevel(CarProperties.SEAT_VENTILATION, c.getIntProperty(CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_DRIVER))
        ventPassengerLevel.value =
            CarProperties.decodeSeatLevel(CarProperties.SEAT_VENTILATION, c.getIntProperty(CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_PASSENGER))
        steeringHeatLevel.value =
            CarProperties.decodeSeatLevel(
                CarProperties.STEERING_WHEEL_HEATING, c.getIntProperty(CarProperties.STEERING_WHEEL_HEATING)
            )
        recircOn.value =
            c.getIntProperty(CarProperties.AIR_CIRCULATION) == CarProperties.CIRCULATION_INNER
        rearDefrostOn.value = c.getIntProperty(CarProperties.DEFROST_REAR) == 1 &&
            !CarProperties.isKnownInactive(c.supportStatus(CarProperties.DEFROST_REAR))
        val fuel = c.getSensorValue(CarProperties.SENSOR_FUEL_PERCENTAGE)
        val liters = CarProperties.fuelLiters(fuel)
        fuelPercent.value = if (liters > 0f) Math.round(fuel) else -1
        fuelLiters.value = if (liters > 0f) Math.round(liters) else -1
    }

    private fun onRecircToggle() {
        val c = car ?: return
        val active = c.getIntProperty(CarProperties.AIR_CIRCULATION) == CarProperties.CIRCULATION_INNER
        val next =
            if (active) CarProperties.CIRCULATION_OUTSIDE else CarProperties.CIRCULATION_INNER
        if (c.setIntProperty(CarProperties.AIR_CIRCULATION, next)) {
            recircOn.value = !active
        }
    }

    private fun onRearDefrostToggle() {
        val c = car ?: return
        val active = c.getIntProperty(CarProperties.DEFROST_REAR) == 1
        if (c.setIntProperty(CarProperties.DEFROST_REAR, if (active) 0 else 1)) {
            // Как в виджете: на заглушённой машине запись проходит, но функция не работает.
            val available = !CarProperties.isKnownInactive(c.supportStatus(CarProperties.DEFROST_REAR))
            rearDefrostOn.value = !active && available
        }
    }

    private fun cycleSteeringHeat() {
        val c = car ?: return
        val raw = c.getIntProperty(CarProperties.STEERING_WHEEL_HEATING)
        val enabled = ModeConfig.enabledLevels(this, CarProperties.STEERING_WHEEL_HEATING, null)
        val next = CarProperties.nextLevel(CarProperties.STEERING_WHEEL_HEATING, raw, enabled, autoToOff = true)
        val encoded = CarProperties.encodeSeatLevel(CarProperties.STEERING_WHEEL_HEATING, next)
        if (c.setIntProperty(CarProperties.STEERING_WHEEL_HEATING, encoded)) {
            steeringHeatLevel.value = next
        }
    }

    private fun cycleClimate(
        propertyId: Int,
        areaId: Int,
        level: androidx.compose.runtime.MutableState<Int>
    ) {
        val c = car ?: return
        val enabled = ModeConfig.enabledLevels(this, propertyId, areaId)
        val next = CarProperties.nextLevel(propertyId, c.getIntProperty(propertyId, areaId), enabled, autoToOff = false)

        if (c.setIntProperty(propertyId, areaId, CarProperties.encodeSeatLevel(propertyId, next))) {
            level.value = next
        }
    }

    /** Читает сохранённые наборы режимов в состояние экрана. */
    private fun loadModeConfig() {
        heatDriverModes.value =
            ModeConfig.enabledLevels(this, CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_DRIVER)
        heatPassengerModes.value =
            ModeConfig.enabledLevels(this, CarProperties.SEAT_HEATING, CarProperties.AREA_SEAT_PASSENGER)
        ventDriverModes.value =
            ModeConfig.enabledLevels(this, CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_DRIVER)
        ventPassengerModes.value =
            ModeConfig.enabledLevels(this, CarProperties.SEAT_VENTILATION, CarProperties.AREA_SEAT_PASSENGER)
        steeringHeatModes.value =
            ModeConfig.enabledLevels(this, CarProperties.STEERING_WHEEL_HEATING, null)
    }

    /** Сохраняет новый набор режимов и обновляет состояние экрана. */
    private fun updateModes(
        propertyId: Int,
        areaId: Int?,
        state: androidx.compose.runtime.MutableState<Set<Int>>,
        levels: Set<Int>,
    ) {
        // Защита: минимум один режим должен остаться включённым.
        if (levels.isEmpty()) return
        ModeConfig.setEnabledLevels(this, propertyId, areaId, levels)
        state.value = levels
    }

    private fun onWiperToggle() {
        val c = car ?: return
        val next = if (wiperServiceOn.value) 0 else 1
        c.setIntProperty(CarProperties.WIPER_SERVICE_POSITION, CarProperties.AREA_FRONT_WIPER, next)
        wiperServiceOn.value = next == 1
    }

    private fun onTrunkSet(open: Boolean) {
        val c = car ?: return
        val command = if (open) CarProperties.TRUNK_OPEN else CarProperties.TRUNK_CLOSE
        c.setIntProperty(CarProperties.TRUNK_COMMAND, CarProperties.AREA_TRUNK, command)
        trunkOpen.value = open
    }

    private fun applySeatProfile(areaId: Int, profileIndex: Int) {
        val c = car ?: return
        c.setIntProperty(
            CarProperties.SEAT_POSITION_RESTORE,
            areaId,
            CarProperties.seatProfileValue(profileIndex)
        )
    }
}

@Composable
private fun ControlScreen(
    modifier: Modifier = Modifier,
    connected: Boolean,
    wiperServiceOn: Boolean,
    trunkOpen: Boolean,
    onWiperToggle: () -> Unit,
    onTrunkOpen: () -> Unit,
    onTrunkClose: () -> Unit,
    onDriverProfile: (Int) -> Unit,
    onPassengerProfile: (Int) -> Unit,
    heatDriverLevel: Int,
    heatPassengerLevel: Int,
    ventDriverLevel: Int,
    ventPassengerLevel: Int,
    onHeatDriver: () -> Unit,
    onHeatPassenger: () -> Unit,
    onVentDriver: () -> Unit,
    onVentPassenger: () -> Unit,
    heatDriverModes: Set<Int>,
    heatPassengerModes: Set<Int>,
    ventDriverModes: Set<Int>,
    ventPassengerModes: Set<Int>,
    onHeatDriverModes: (Set<Int>) -> Unit,
    onHeatPassengerModes: (Set<Int>) -> Unit,
    onVentDriverModes: (Set<Int>) -> Unit,
    onVentPassengerModes: (Set<Int>) -> Unit,
    steeringHeatLevel: Int,
    onHeatSteering: () -> Unit,
    steeringHeatModes: Set<Int>,
    onSteeringHeatModes: (Set<Int>) -> Unit,
    recircOn: Boolean,
    onRecircToggle: () -> Unit,
    rearDefrostOn: Boolean,
    onRearDefrostToggle: () -> Unit,
    fuelPercent: Int,
    fuelLiters: Int,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringRes(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = if (connected) "Подключено к машине" else "Нет соединения с машиной",
            style = MaterialTheme.typography.bodySmall,
        )

        // Дворники
        FunctionCard(title = stringRes(R.string.wiper_service_label)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = if (wiperServiceOn) stringRes(R.string.wiper_service_on) else stringRes(R.string.wiper_service_off))
                Switch(checked = wiperServiceOn, onCheckedChange = { onWiperToggle() }, enabled = connected)
            }
        }

        // Багажник
        FunctionCard(title = stringRes(R.string.trunk_label)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onTrunkOpen, enabled = connected) { Text("Открыть") }
                OutlinedButton(onClick = onTrunkClose, enabled = connected) { Text("Закрыть") }
            }
        }

        // Память сиденья водителя (2 профиля)
        FunctionCard(title = stringRes(R.string.seat_memory_driver)) {
            ProfileRow(enabled = connected, count = 2, onProfile = onDriverProfile)
        }

        // Память сиденья пассажира (3 профиля)
        FunctionCard(title = stringRes(R.string.seat_memory_passenger)) {
            ProfileRow(enabled = connected, count = 3, onProfile = onPassengerProfile)
        }

        // Подогрев / вентиляция (цикл по включённым режимам, см. чипы в карточке)
        FunctionCard(title = stringRes(R.string.heat_driver_label)) {
            ClimateRow(enabled = connected, level = heatDriverLevel, onCycle = onHeatDriver,
                modes = heatDriverModes, onModesChange = onHeatDriverModes)
        }
        FunctionCard(title = stringRes(R.string.heat_passenger_label)) {
            ClimateRow(enabled = connected, level = heatPassengerLevel, onCycle = onHeatPassenger,
                modes = heatPassengerModes, onModesChange = onHeatPassengerModes)
        }
        FunctionCard(title = stringRes(R.string.vent_driver_label)) {
            ClimateRow(enabled = connected, level = ventDriverLevel, onCycle = onVentDriver,
                modes = ventDriverModes, onModesChange = onVentDriverModes)
        }
        FunctionCard(title = stringRes(R.string.vent_passenger_label)) {
            ClimateRow(enabled = connected, level = ventPassengerLevel, onCycle = onVentPassenger,
                modes = ventPassengerModes, onModesChange = onVentPassengerModes)
        }
        FunctionCard(title = stringRes(R.string.heat_steering_label)) {
            ClimateRow(enabled = connected, level = steeringHeatLevel, onCycle = onHeatSteering,
                modes = steeringHeatModes, onModesChange = onSteeringHeatModes)
        }

        // Рециркуляция
        FunctionCard(title = stringRes(R.string.recirc_label)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = if (recircOn) "Включена" else "Выключена")
                Switch(checked = recircOn, onCheckedChange = { onRecircToggle() }, enabled = connected)
            }
        }

        // Обогрев заднего стекла
        FunctionCard(title = stringRes(R.string.rear_defrost_label)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = if (rearDefrostOn) "Включён" else "Выключен")
                Switch(checked = rearDefrostOn, onCheckedChange = { onRearDefrostToggle() }, enabled = connected)
            }
        }

        // Топливо (только показ)
        FunctionCard(title = stringRes(R.string.fuel_label)) {
            val pctText = if (fuelPercent >= 0) "$fuelPercent%" else "—"
            val text = if (fuelLiters >= 0) "$pctText · $fuelLiters л" else pctText
            Text(text = text)
        }

        PsdModuleCard()
        AboutCard()
    }
}

@Composable
private fun PsdModuleCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    FunctionCard(title = "Экран пассажира") {
        Text(text = "Виджеты на экране пассажира ставятся Magisk-модулем. Обновления модуля потом приходят в Magisk.")
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                status = "Установка модуля…"
                scope.launch {
                    val error = withContext(Dispatchers.IO) { AppUpdater.installPsdModule(context) }
                    busy = false
                    status = error ?: "Модуль установлен. Перезагрузите ГУ — виджеты появятся на экране пассажира."
                }
            },
        ) { Text("Установить модуль") }
        status?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun AboutCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentVersion = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var offer by remember { mutableStateOf<AppUpdater.Check.Available?>(null) }

    FunctionCard(title = stringRes(R.string.about_title)) {
        Text(text = "Версия $currentVersion")
        Text(text = stringRes(R.string.about_author))
        Text(
            text = "github.com/Schum-io/Geely_Monjaro_Widgets",
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Schum-io/Geely_Monjaro_Widgets"))
                )
            },
        )
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                status = "Проверка обновлений…"
                scope.launch {
                    val result = withContext(Dispatchers.IO) { AppUpdater.check(currentVersion) }
                    busy = false
                    status = when (result) {
                        is AppUpdater.Check.Available -> "Доступна версия ${result.version}"
                        AppUpdater.Check.UpToDate -> "Установлена последняя версия"
                        is AppUpdater.Check.Failed -> result.message
                    }
                    offer = result as? AppUpdater.Check.Available
                }
            },
        ) { Text("Проверить обновления") }
        status?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
    }

    offer?.let { available ->
        AlertDialog(
            onDismissRequest = { offer = null },
            title = { Text("Доступна версия ${available.version}") },
            text = { Text("Сейчас установлена $currentVersion. Скачать и установить обновление?") },
            confirmButton = {
                TextButton(onClick = {
                    offer = null
                    busy = true
                    status = "Загрузка обновления…"
                    scope.launch {
                        val error = withContext(Dispatchers.IO) {
                            AppUpdater.update(context, available.apkUrl)
                        }
                        busy = false
                        status = error
                    }
                }) { Text("Обновить") }
            },
            dismissButton = { TextButton(onClick = { offer = null }) { Text("Позже") } },
        )
    }
}

@Composable
private fun ClimateRow(
    enabled: Boolean,
    level: Int,
    onCycle: () -> Unit,
    modes: Set<Int>,
    onModesChange: (Set<Int>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = if (level == 0) "Выключено" else "Уровень $level")
            Button(onClick = onCycle, enabled = enabled) { Text("Переключить") }
        }
        ModeChips(modes = modes, onModesChange = onModesChange)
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

@Composable
private fun ProfileRow(enabled: Boolean, count: Int, onProfile: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0 until count) {
            Button(onClick = { onProfile(i) }, enabled = enabled) { Text("${i + 1}") }
        }
    }
}

@Composable
private fun FunctionCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun stringRes(id: Int): String = androidx.compose.ui.res.stringResource(id)
