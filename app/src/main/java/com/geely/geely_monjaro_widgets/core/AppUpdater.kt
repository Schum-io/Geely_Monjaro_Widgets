package com.geely.geely_monjaro_widgets.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Обновление из GitHub Releases. Методы check и update блокирующие — звать не из UI-потока.
 */
object AppUpdater {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/Schum-io/Geely_Monjaro_Widgets/releases/latest"

    sealed interface Check {
        data class Available(val version: String, val apkUrl: String) : Check
        data object UpToDate : Check
        data class Failed(val message: String) : Check
    }

    fun check(currentVersion: String): Check = try {
        val release = open(LATEST_RELEASE_URL).inputStream.use {
            JSONObject(it.bufferedReader().readText())
        }
        val version = release.getString("tag_name")
        val assets = release.getJSONArray("assets")
        val apkUrl = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") }
            ?.getString("browser_download_url")
        when {
            !isNewer(version, currentVersion) -> Check.UpToDate
            apkUrl == null -> Check.Failed("В релизе $version нет APK")
            else -> Check.Available(version, apkUrl)
        }
    } catch (e: Exception) {
        Check.Failed(describe(e))
    }

    /**
     * Скачивает APK и открывает штатный установщик. Возвращает текст ошибки или null.
     */
    fun update(context: Context, apkUrl: String): String? = try {
        val apk = File(context.cacheDir, "updates/update.apk").apply { parentFile?.mkdirs() }
        open(apkUrl).inputStream.use { input -> apk.outputStream().use { input.copyTo(it) } }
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
    } catch (e: Exception) {
        describe(e)
    }

    /**
     * Ставит Magisk-модуль экрана пассажира из assets (`magisk --install-module`, нужен root).
     * Блокирующий. Возвращает текст ошибки или null; после установки нужна перезагрузка ГУ.
     */
    fun installPsdModule(context: Context): String? = try {
        val zip = File(context.cacheDir, "updates/psd_module.zip").apply { parentFile?.mkdirs() }
        context.assets.open("psd_module.zip").use { input -> zip.outputStream().use { input.copyTo(it) } }
        if (su("magisk --install-module ${zip.absolutePath}")) null
        else "Не удалось установить модуль: нет root-доступа Magisk"
    } catch (e: Exception) {
        describe(e)
    }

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

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Monjaro-Widgets") // без него GitHub API отвечает 403
            if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP $responseCode")
        }

    private fun describe(e: Exception): String = when (e) {
        is UnknownHostException, is ConnectException,
        is NoRouteToHostException, is SocketTimeoutException -> "Нет подключения к интернету"
        else -> "Ошибка: ${e.message ?: e.javaClass.simpleName}"
    }

    private fun su(command: String): Boolean = try {
        Runtime.getRuntime().exec(arrayOf("su", "-c", command)).waitFor() == 0
    } catch (e: IOException) {
        false
    }
}
