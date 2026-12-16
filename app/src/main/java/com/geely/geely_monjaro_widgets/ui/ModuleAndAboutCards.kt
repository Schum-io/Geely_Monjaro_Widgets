package com.geely.geely_monjaro_widgets.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.geely.geely_monjaro_widgets.BuildConfig
import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.AppUpdater
import com.geely.geely_monjaro_widgets.core.Changelog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Magisk-модули, которые ставятся из приложения. */
@Composable
fun ModuleCards() {
    ModuleCard(
        title = "Экран пассажира",
        description = "Виджеты на экране пассажира ставятся Magisk-модулем. Обновления модуля потом приходят в Magisk.",
        moduleId = AppUpdater.PSD_MODULE_ID,
        buttonText = "Установить модуль ${BuildConfig.PSD_MODULE_VERSION}",
        progressText = "Установка модуля…",
        rebootText = "Чтобы виджеты появились на экране пассажира, перезагрузите ГУ. Делайте это на стоянке.",
        newVersion = { BuildConfig.PSD_MODULE_VERSION },
        install = { context, _ -> AppUpdater.installPsdModule(context) },
    )
    ModuleCard(
        title = "Расширенный климат",
        description = "Подогрев руля, подогрев, вентиляция и массаж сидений — сразу на главном экране " +
            "климата. Magisk-модуль oneOS_Hvac, только для Geely Monjaro REST 1 с модифицированной прошивкой (GMC и другие).",
        moduleId = AppUpdater.HVAC_MODULE_ID,
        buttonText = "Скачать и установить",
        progressText = "Скачивание (~70 МБ)…",
        rebootText = "Чтобы включился новый климат, перезагрузите ГУ. Делайте это на стоянке.",
        newVersion = AppUpdater::latestHvacVersion,
        install = AppUpdater::installHvacModule,
        details = { HvacDetails() },
    )
}

/**
 * Magisk-модуль: какая версия стоит и кнопка установки. [newVersion] — какая версия будет установлена
 * (null — неизвестно), [install] сообщает процент скачивания и возвращает ошибку или null; обе блокирующие.
 */
@Composable
private fun ModuleCard(
    title: String,
    description: String,
    moduleId: String,
    buttonText: String,
    progressText: String,
    rebootText: String,
    newVersion: () -> String?,
    install: (Context, (Int) -> Unit) -> String?,
    details: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var askReboot by remember { mutableStateOf(false) }
    var installed by remember { mutableStateOf("Проверка установленной версии…") }
    var showDetails by remember { mutableStateOf(false) }
    var reinstallVersion by remember { mutableStateOf<String?>(null) }
    var percent by remember { mutableStateOf<Int?>(null) }

    fun startInstall() {
        busy = true
        status = progressText
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                install(context) {
                    percent = it
                    status = if (it < 100) "Скачивание: $it%" else "Установка модуля…"
                }
            }
            busy = false
            percent = null
            status = error ?: "Модуль установлен. Перезагрузите ГУ."
            askReboot = error == null
        }
    }

    // askReboot: после установки модуля перечитываем версию.
    LaunchedEffect(askReboot) {
        installed = withContext(Dispatchers.IO) { AppUpdater.moduleStatus(moduleId) }
    }

    FunctionCard(title = title) {
        Text(text = description)
        Text(text = installed)
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                status = "Проверка версии…"
                scope.launch {
                    val sameVersion = withContext(Dispatchers.IO) {
                        newVersion()?.takeIf { AppUpdater.isModuleInstalled(moduleId, it) }
                    }
                    if (sameVersion == null) {
                        startInstall()
                    } else {
                        busy = false
                        status = null
                        reinstallVersion = sameVersion
                    }
                }
            },
        ) { Text(buttonText) }
        ProgressStatus(status, percent)
        if (details != null) {
            OutlinedButton(onClick = { showDetails = true }) { Text("Подробно") }
        }
    }

    if (showDetails && details != null) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            // Шире стандартных 560dp: иначе на экране ГУ скриншоты мелкие.
            modifier = Modifier.padding(16.dp).widthIn(max = 1000.dp).fillMaxWidth(),
            properties = DialogProperties(usePlatformDefaultWidth = false),
            title = { Text(title) },
            text = details,
            confirmButton = { TextButton(onClick = { showDetails = false }) { Text("Закрыть") } },
        )
    }

    reinstallVersion?.let { version ->
        AlertDialog(
            onDismissRequest = { reinstallVersion = null },
            title = { Text("Модуль уже установлен") },
            text = { Text("Версия $version уже установлена. Хотите переустановить?") },
            confirmButton = {
                TextButton(onClick = {
                    reinstallVersion = null
                    startInstall()
                }) { Text("Переустановить") }
            },
            dismissButton = { TextButton(onClick = { reinstallVersion = null }) { Text("Отмена") } },
        )
    }

    if (askReboot) {
        RebootDialog(title = "Модуль установлен", text = rebootText, onClose = { askReboot = false })
    }
}

/** Что добавляет модуль климата: описание и скриншоты. */
@Composable
private fun HvacDetails() {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Функции, которые в штатном климате спрятаны в меню, появляются на его главном экране.")
        HvacFeature(
            title = "Передний ряд",
            text = "Подогрев и вентиляция сидений водителя и пассажира, подогрев руля, массаж сиденья водителя.",
            image = R.drawable.hvac_front,
        )
        HvacFeature(
            title = "Задний ряд",
            text = "Подогрев левого и правого сидений — кнопка «2 ряд».",
            image = R.drawable.hvac_rear,
        )
        HvacFeature(
            title = "Отключить автозакрытие",
            text = "Штатное окно климата закрывается само через 10 секунд. Новый переключатель в настройках " +
                "климата (шестерёнка) оставляет его открытым.",
            image = R.drawable.hvac_autoclose,
        )
        Text(
            "Модуль заменяет штатное приложение климата. Чтобы вернуть штатное, удалите модуль " +
                "oneOS_Hvac в Magisk и перезагрузите ГУ."
        )
    }
}

@Composable
private fun HvacFeature(title: String, text: String, image: Int) {
    Text(text = title, style = MaterialTheme.typography.titleMedium)
    Text(text)
    Image(
        painter = painterResource(image),
        contentDescription = title,
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** После установки новой версии предлагает перезагрузить ГУ, иначе лаунчер покажет старые иконки. */
@Composable
fun InstalledDialog() {
    val context = LocalContext.current
    var show by remember { mutableStateOf(AppUpdater.isRebootNeeded(context)) }
    if (!show) return
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    RebootDialog(
        title = "Установлена версия $version",
        text = "Чтобы обновились иконки и список виджетов, перезагрузите ГУ. Делайте это на стоянке.",
        onClose = {
            AppUpdater.skipReboot(context)
            show = false
        },
    )
}

@Composable
private fun RebootDialog(title: String, text: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(if (failed) "Нет root-доступа. Перезагрузите ГУ вручную." else text) },
        confirmButton = {
            if (failed) {
                TextButton(onClick = onClose) { Text("Понятно") }
            } else {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            failed = !withContext(Dispatchers.IO) { AppUpdater.reboot() }
                        }
                    },
                ) { Text("Перезагрузить") }
            }
        },
        dismissButton = {
            if (!failed) TextButton(onClick = onClose) { Text("Позже") }
        },
    )
}

@Composable
fun AboutCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentVersion = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var percent by remember { mutableStateOf<Int?>(null) }
    var offer by remember { mutableStateOf<AppUpdater.Check.Available?>(null) }
    var showHistory by remember { mutableStateOf(false) }

    FunctionCard(title = stringResource(R.string.about_title)) {
        Text(text = "Версия $currentVersion")
        Text(text = stringResource(R.string.about_author))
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
        ProgressStatus(status, percent)
        OutlinedButton(onClick = { showHistory = true }) { Text("История версий") }
    }

    if (showHistory) {
        val versions = remember { Changelog.load(context) }
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("История версий") },
            text = { VersionList(versions) },
            confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Закрыть") } },
        )
    }

    offer?.let { available ->
        AlertDialog(
            onDismissRequest = { offer = null },
            title = { Text("Доступна версия ${available.version}") },
            text = {
                VersionList(
                    versions = available.changes,
                    intro = "Сейчас установлена $currentVersion. Скачать и установить обновление?",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    offer = null
                    busy = true
                    status = "Загрузка обновления…"
                    scope.launch {
                        val error = withContext(Dispatchers.IO) {
                            AppUpdater.update(context, available.apkUrl) {
                                percent = it
                                status = if (it < 100) "Загрузка обновления: $it%" else "Установка обновления…"
                            }
                        }
                        busy = false
                        percent = null
                        status = error
                    }
                }) { Text("Обновить") }
            },
            dismissButton = { TextButton(onClick = { offer = null }) { Text("Позже") } },
        )
    }
}

/** Строка состояния под кнопкой и полоса, пока идёт скачивание ([percent] не null). */
@Composable
private fun ProgressStatus(status: String?, percent: Int?) {
    status?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
    percent?.let { LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth()) }
}

/** Прокручиваемый список «версия — что изменилось» для диалогов. */
@Composable
private fun VersionList(versions: List<Changelog.Version>, intro: String? = null) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        intro?.let { Text(it) }
        versions.forEach {
            Text(text = it.name, style = MaterialTheme.typography.titleMedium)
            Text(it.changes)
        }
    }
}

@Composable
fun FunctionCard(title: String, content: @Composable () -> Unit) {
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
