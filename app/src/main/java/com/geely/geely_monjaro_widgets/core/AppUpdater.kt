package com.geely.geely_monjaro_widgets.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Обновление из GitHub Releases. Методы check и update блокирующие — звать не из UI-потока.
 */
object AppUpdater {

    private const val RELEASES_URL =
        "https://api.github.com/repos/Schum-io/Geely_Monjaro_Widgets/releases"
    private const val KEY_REBOOT_SKIPPED = "reboot_skipped_install"
    /** Файл релиза, а не API GitHub: у API лимит 60 запросов в час на IP, общий для многих машин. */
    private const val HVAC_UPDATE_URL =
        "https://github.com/Schum-io/Geely_Monjaro_oneOS_Hvac/releases/latest/download/update.json"

    private val installing = AtomicBoolean()

    /** id Magisk-модулей (из их module.prop). */
    const val PSD_MODULE_ID = "monjaro_psd_widgets_overlay"
    const val HVAC_MODULE_ID = "oneOS_Hvac"

    sealed interface Check {
        /** [changes] — что нового во всех версиях после установленной, от новых к старым. */
        data class Available(
            val version: String,
            val apkUrl: String,
            val changes: List<Changelog.Version>,
        ) : Check
        data object UpToDate : Check
        data class Failed(val message: String) : Check
    }

    fun check(currentVersion: String): Check = try {
        val newer = open(RELEASES_URL).inputStream.use { JSONArray(it.bufferedReader().readText()) }
            .objects()
            .filter { !it.getBoolean("prerelease") && isNewer(it.getString("tag_name"), currentVersion) }
        val release = newer.firstOrNull()
        val version = release?.versionName()
        val apkUrl = release?.assetUrl(".apk")
        when {
            version == null -> Check.UpToDate
            apkUrl == null -> Check.Failed("В релизе $version нет APK")
            else -> Check.Available(version, apkUrl, newer.map {
                Changelog.Version(it.versionName(), Changelog.plainText(it.optString("body")))
            })
        }
    } catch (e: Exception) {
        Check.Failed(describe(e))
    }

    private fun JSONObject.versionName() = getString("tag_name").removePrefix("v")

    private fun JSONObject.assetUrl(extension: String): String? = getJSONArray("assets").objects()
        .firstOrNull { it.getString("name").endsWith(extension) }
        ?.getString("browser_download_url")

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    /**
     * Скачивает APK и открывает штатный установщик. Возвращает текст ошибки или null.
     * [onPercent] — сколько процентов скачано, зовётся из потока загрузки.
     */
    fun update(context: Context, apkUrl: String, onPercent: (Int) -> Unit): String? = exclusive {
        val apk = File(context.cacheDir, "updates/update.apk").apply { parentFile?.mkdirs() }
        download(apkUrl, apk, onPercent)
        // На ГУ может не быть экрана «неизвестные источники» — выдаём разрешение себе через root.
        if (!context.packageManager.canRequestPackageInstalls()) {
            su("appops set ${context.packageName} REQUEST_INSTALL_PACKAGES allow")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            null
        } catch (e: ActivityNotFoundException) {
            // В прошивке нет штатного установщика — ставим через root.
            if (su("pm install -r ${apk.absolutePath}")) null
            else "Не удалось установить: нет установщика и root"
        }
    }

    /**
     * Ставит Magisk-модуль экрана пассажира из assets (`magisk --install-module`, нужен root).
     * Блокирующий. Возвращает текст ошибки или null; после установки нужна перезагрузка ГУ.
     */
    fun installPsdModule(context: Context): String? = installModule(context) { zip ->
        context.assets.open("psd_module.zip").use { input -> zip.outputStream().use { input.copyTo(it) } }
    }

    /** То же для модуля климата, но zip скачивается из последнего релиза на GitHub. */
    fun installHvacModule(context: Context, onPercent: (Int) -> Unit): String? = installModule(context) { zip ->
        download(hvacUpdate().getString("zipUrl"), zip, onPercent)
    }

    /** Версия модуля климата в последнем релизе. Блокирующий. null — узнать не удалось. */
    fun latestHvacVersion(): String? = try {
        hvacUpdate().getString("version")
    } catch (e: Exception) {
        null // причину покажет сама установка: она начинается с того же запроса
    }

    private fun hvacUpdate(): JSONObject =
        open(HVAC_UPDATE_URL).inputStream.use { JSONObject(it.bufferedReader().readText()) }

    private fun installModule(context: Context, fetch: (File) -> Unit): String? = exclusive {
        val zip = File(context.cacheDir, "updates/module.zip").apply { parentFile?.mkdirs() }
        try {
            fetch(zip)
            val (exitCode, output) = runSu("magisk --install-module ${zip.absolutePath}", withErrors = true)
            if (exitCode == 0) null else moduleError(output)
        } finally {
            zip.delete() // модуль климата — ~70 МБ
        }
    }

    /**
     * Одна установка за раз: файлы в cacheDir/updates общие, вторая испортила бы файл первой.
     * Возвращает текст ошибки или null.
     */
    internal fun exclusive(install: () -> String?): String? {
        if (!installing.compareAndSet(false, true)) return "Установка уже идёт"
        return try {
            install()
        } catch (e: Exception) {
            describe(e)
        } finally {
            installing.set(false)
        }
    }

    /**
     * Причина — последняя строка ответа Magisk: там пишет и он, и сам модуль. Нет root — если su
     * не запустился ([output] null) или отказал: тогда он пишет только «Permission denied».
     */
    internal fun moduleError(output: String?): String {
        val reason = output?.lines()?.lastOrNull { it.isNotBlank() }?.trim('!', ' ')
        return "Не удалось установить модуль: " +
            if (reason == null || reason == "Permission denied") "нет root-доступа Magisk" else reason
    }

    /** Какая версия модуля стоит в Magisk — текст для экрана. Блокирующий. */
    fun moduleStatus(moduleId: String): String =
        describeModule(readModuleProp(moduleId))

    /** Стоит ли в Magisk именно эта версия модуля. Блокирующий. Нет root — false. */
    fun isModuleInstalled(moduleId: String, version: String): Boolean =
        moduleVersion(readModuleProp(moduleId)) == version

    // Нет файла — не ошибка (модуль не ставили), поэтому ненулевой код остаётся только у отказа в root.
    private fun readModuleProp(moduleId: String): String? =
        suOutput("cat /data/adb/modules/$moduleId/module.prop 2>/dev/null || true")

    internal fun moduleVersion(moduleProp: String?): String? =
        moduleProp?.lines()?.firstOrNull { it.startsWith("version=") }?.substringAfter('=')?.trim()

    /** [moduleProp] — содержимое module.prop: null — нет root, пусто — модуль не установлен. */
    internal fun describeModule(moduleProp: String?): String {
        if (moduleProp == null) return "Нет root-доступа. Проверьте версию модуля в Magisk."
        if (moduleProp.isBlank()) return "Модуль не установлен"
        val version = moduleVersion(moduleProp)
        return if (version.isNullOrEmpty()) "Проверьте версию модуля в Magisk." else "Установлена версия модуля: $version"
    }

    /**
     * Штатный лаунчер держит иконки и список виджетов в памяти и после установки APK их не
     * перечитывает — помогает только перезагрузка. true, если её ещё не было и не нажали «Позже».
     */
    fun isRebootNeeded(context: Context): Boolean = isRebootNeeded(
        installedAt = installedAt(context),
        skippedInstall = prefs(context).getLong(KEY_REBOOT_SKIPPED, 0L),
        bootedAt = System.currentTimeMillis() - SystemClock.elapsedRealtime(),
    )

    internal fun isRebootNeeded(installedAt: Long, skippedInstall: Long, bootedAt: Long): Boolean =
        installedAt > bootedAt && installedAt != skippedInstall

    /** Больше не напоминать о перезагрузке для этой установки. */
    fun skipReboot(context: Context) =
        prefs(context).edit().putLong(KEY_REBOOT_SKIPPED, installedAt(context)).apply()

    /** Перезагружает ГУ через root. Блокирующий. false — нет root. */
    fun reboot(): Boolean = su("svc power reboot || reboot")

    private fun installedAt(context: Context): Long =
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime

    private fun prefs(context: Context) =
        context.getSharedPreferences("app_updater", Context.MODE_PRIVATE)

    /** true, если версия из тега (v1.3.0, release-1.2) новее текущей. */
    internal fun isNewer(remote: String, current: String): Boolean {
        val r = versionParts(remote)
        val c = versionParts(current)
        for (i in 0 until maxOf(r.size, c.size)) {
            val diff = r.getOrElse(i) { 0 } - c.getOrElse(i) { 0 }
            if (diff != 0) return diff > 0
        }
        return false
    }

    private fun versionParts(version: String): List<Int> =
        Regex("""\d+(\.\d+)*""").find(version)?.value
            ?.split('.')?.map { it.toIntOrNull() ?: 0 }
            ?: emptyList()

    private fun download(url: String, file: File, onPercent: (Int) -> Unit) {
        val connection = open(url)
        connection.inputStream.use { input ->
            file.outputStream().use { copy(input, it, connection.contentLengthLong, onPercent) }
        }
    }

    /** [onPercent] зовётся, только когда процент изменился; [total] <= 0 — размер неизвестен, не зовётся. */
    internal fun copy(input: InputStream, output: OutputStream, total: Long, onPercent: (Int) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        var shown = -1
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return
            output.write(buffer, 0, count)
            copied += count
            val percent = if (total > 0) (copied * 100 / total).toInt() else shown
            if (percent != shown) {
                shown = percent
                onPercent(percent)
            }
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Monjaro-Widgets") // без него GitHub API отвечает 403
            if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP $responseCode")
        }

    private fun describe(e: Exception): String = when (e) {
        // SocketException — и нет маршрута, и обрыв посреди скачивания.
        is UnknownHostException, is SocketException, is SocketTimeoutException -> "Нет подключения к интернету"
        else -> "Ошибка: ${e.message ?: e.javaClass.simpleName}"
    }

    private fun su(command: String): Boolean = suOutput(command) != null

    /** Вывод команды от root; null — root нет или команда завершилась с ошибкой. */
    private fun suOutput(command: String): String? =
        runSu(command).let { (exitCode, output) -> output.takeIf { exitCode == 0 } }

    /** Код завершения и вывод команды от root; su не запустился — код -1 и null. */
    private fun runSu(command: String, withErrors: Boolean = false): Pair<Int, String?> = try {
        val process = ProcessBuilder("su", "-c", command).redirectErrorStream(withErrors).start()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor() to output
    } catch (e: IOException) {
        -1 to null
    }
}
