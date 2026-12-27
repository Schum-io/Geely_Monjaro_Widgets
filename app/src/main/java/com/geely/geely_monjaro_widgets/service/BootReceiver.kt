package com.geely.geely_monjaro_widgets.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Поднимает сервис синхронизации после загрузки системы и после обновления приложения. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            CarStateService.ensureStarted(context)
        }
    }
}
