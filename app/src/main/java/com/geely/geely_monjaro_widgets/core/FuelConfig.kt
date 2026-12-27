package com.geely.geely_monjaro_widgets.core

import android.content.Context

/**
 * Настройка «ёмкость бака»: прибавлять ли к литрам резерв под нулём датчика (62 л) или
 * считать только топливо до его нуля (55 л). Читают и виджет, и экран приложения.
 */
object FuelConfig {

    private const val PREFS_NAME = "fuel_config"
    private const val KEY_WITH_RESERVE = "with_reserve"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** По умолчанию без резерва: литры сходятся с процентами машины. */
    fun withReserve(context: Context): Boolean = prefs(context).getBoolean(KEY_WITH_RESERVE, false)

    fun setWithReserve(context: Context, withReserve: Boolean) =
        prefs(context).edit().putBoolean(KEY_WITH_RESERVE, withReserve).apply()
}
