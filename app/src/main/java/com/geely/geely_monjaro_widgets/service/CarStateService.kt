package com.geely.geely_monjaro_widgets.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.geely.geely_monjaro_widgets.R
import com.geely.geely_monjaro_widgets.core.CarProperties
import com.geely.geely_monjaro_widgets.widget.climate.AirConditionerWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.DriverSeatHeatWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.DriverSeatVentWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.PassengerSeatHeatWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.PassengerSeatVentWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.RearDefrostWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.RecirculationWidgetProvider
import com.geely.geely_monjaro_widgets.widget.climate.SteeringWheelHeatWidgetProvider
import com.geely.geely_monjaro_widgets.widget.drive.HillDescentWidgetProvider
import com.geely.geely_monjaro_widgets.widget.fuel.FuelWidgetProvider
import com.geely.geely_monjaro_widgets.widget.maintenance.MaintenanceWidgetProvider
import com.geely.geely_monjaro_widgets.widget.seat.DriverSeatMemoryWidgetProvider
import com.geely.geely_monjaro_widgets.widget.seat.PassengerSeatMemoryWidgetProvider
import com.geely.geely_monjaro_widgets.widget.trunk.TrunkWidgetProvider
import com.geely.geely_monjaro_widgets.widget.wipers.WiperServiceWidgetProvider
import com.geely.os.car.GlyCar
import com.geely.os.car.GlyCarSensorWatcher
import com.geely.os.car.GlyCarValueWatcher
import com.geely.os.car.IGlyCar

/**
 * Фоновый сервис: держит соединение с машиной и подписывается на изменения
 * свойств. При изменении (в т.ч. через штатное меню) обновляет соответствующие
 * виджеты, которые перечитывают своё актуальное состояние.
 *
 * Виджет-провайдер — это broadcast-receiver и не живёт постоянно, поэтому live-
 * синхронизация требует отдельного долгоживущего компонента.
 */
class CarStateService : Service() {

    private lateinit var car: IGlyCar

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        car = GlyCar.get(this)
        car.registerValueWatcher(CarProperties.WATCHED_PROPERTIES, watcher)
        car.registerSensorWatcher(CarProperties.WATCHED_SENSORS, sensorWatcher)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_RELAY) relayToProvider(intent)
        return START_STICKY
    }

    /** Доставляет действие клика провайдеру виджета уже в «тёплом» процессе. */
    private fun relayToProvider(intent: Intent) {
        val target = intent.getStringExtra(EXTRA_TARGET) ?: return
        val relayAction = intent.getStringExtra(EXTRA_RELAY_ACTION) ?: return
        val forward = Intent(relayAction).apply {
            component = ComponentName(this@CarStateService, target)
            intent.extras?.let { putExtras(it) }
        }
        deliver(forward)
    }

    /**
     * Вызывает провайдер напрямую, как штатный климат вызывает команду из обработчика
     * нажатия. sendBroadcast шёл через системную очередь, которая в первые минуты после
     * запуска машины задерживала клик.
     */
    private fun deliver(intent: Intent) {
        try {
            val provider = Class.forName(intent.component!!.className)
                .getDeclaredConstructor().newInstance() as BroadcastReceiver
            provider.onReceive(this, intent)
        } catch (t: Throwable) {
            Log.w(TAG, "deliver ${intent.action} to ${intent.component} failed", t)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        car.unregisterValueWatcher(watcher)
        car.unregisterSensorWatcher(sensorWatcher)
    }

    private val watcher = GlyCarValueWatcher { propertyId, _ ->
        for (provider in providersFor(propertyId)) {
            updateProvider(provider)
        }
    }

    /** Топливо → виджет топлива; остаток до ТО → виджет ТО; зажигание и режим машины → кнопки климата (hvacEnable). */
    private val sensorWatcher = GlyCarSensorWatcher { sensorType, _ ->
        when (sensorType) {
            CarProperties.SENSOR_IGNITION, CarProperties.SENSOR_CAR_MODE -> CLIMATE_PROVIDERS.forEach(::updateProvider)
            CarProperties.SENSOR_SERVICE_DISTANCE, CarProperties.SENSOR_SERVICE_TIME ->
                updateProvider(MaintenanceWidgetProvider::class.java)
            else -> updateProvider(FuelWidgetProvider::class.java)
        }
    }

    private fun providersFor(propertyId: Int): List<Class<*>> = when (propertyId) {
        CarProperties.WIPER_SERVICE_POSITION -> listOf(WiperServiceWidgetProvider::class.java)
        CarProperties.TRUNK_STATE -> listOf(TrunkWidgetProvider::class.java)
        CarProperties.SEAT_HEATING -> listOf(
            DriverSeatHeatWidgetProvider::class.java,
            PassengerSeatHeatWidgetProvider::class.java,
        )
        CarProperties.SEAT_VENTILATION -> listOf(
            DriverSeatVentWidgetProvider::class.java,
            PassengerSeatVentWidgetProvider::class.java,
        )
        CarProperties.STEERING_WHEEL_HEATING -> listOf(SteeringWheelHeatWidgetProvider::class.java)
        CarProperties.AIR_CIRCULATION -> listOf(RecirculationWidgetProvider::class.java)
        CarProperties.AC -> listOf(AirConditionerWidgetProvider::class.java)
        CarProperties.DEFROST_REAR -> listOf(RearDefrostWidgetProvider::class.java)
        CarProperties.HDC_SWITCH -> listOf(HillDescentWidgetProvider::class.java)
        CarProperties.SEAT_POSITION_RESTORE -> listOf(
            DriverSeatMemoryWidgetProvider::class.java,
            PassengerSeatMemoryWidgetProvider::class.java,
        )
        else -> emptyList()
    }

    /**
     * Триггерит onUpdate провайдера — он перечитает состояние и перерисуется. Watcher
     * зовёт нас с потока ECarX, а провайдеры рассчитаны на главный поток.
     */
    private fun updateProvider(provider: Class<*>) = mainHandler.post {
        val manager = AppWidgetManager.getInstance(this)
        val ids = manager.getAppWidgetIds(ComponentName(this, provider))
        if (ids.isEmpty()) return@post
        deliver(Intent(this, provider).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        })
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Состояние машины",
            NotificationManager.IMPORTANCE_MIN,
        )
        manager.createNotificationChannel(channel)
        val notification: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Monjaro Widgets")
            .setContentText("Синхронизация состояния виджетов")
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "CarStateService"

        private val CLIMATE_PROVIDERS = listOf(
            DriverSeatHeatWidgetProvider::class.java,
            PassengerSeatHeatWidgetProvider::class.java,
            DriverSeatVentWidgetProvider::class.java,
            PassengerSeatVentWidgetProvider::class.java,
            SteeringWheelHeatWidgetProvider::class.java,
            RecirculationWidgetProvider::class.java,
            AirConditionerWidgetProvider::class.java,
            RearDefrostWidgetProvider::class.java,
        )
        private const val CHANNEL_ID = "car_state_sync"
        private const val NOTIFICATION_ID = 1

        private const val ACTION_RELAY = "com.geely.geely_monjaro_widgets.action.RELAY"
        private const val EXTRA_TARGET = "com.geely.geely_monjaro_widgets.extra.TARGET"
        private const val EXTRA_RELAY_ACTION = "com.geely.geely_monjaro_widgets.extra.RELAY_ACTION"

        /** Запускает сервис, если ещё не запущен (idempotent). */
        fun ensureStarted(context: Context) {
            if (!GlyCar.isSupported()) return
            try {
                val intent = Intent(context, CarStateService::class.java)
                context.startForegroundService(intent)
            } catch (t: Throwable) {
                Log.w(TAG, "ensureStarted failed", t)
            }
        }

        /**
         * PendingIntent клика виджета: запускает foreground-сервис (быстрый путь,
         * греет процесс), который ретранслирует [action] провайдеру [target].
         * [uniqueTag] делает PendingIntent уникальным (filterEquals игнорирует extras).
         */
        fun actionPendingIntent(
            context: Context,
            requestCode: Int,
            target: Class<*>,
            action: String,
            uniqueTag: String,
            extras: Bundle? = null,
        ): PendingIntent {
            val intent = Intent(context, CarStateService::class.java).apply {
                this.action = ACTION_RELAY
                data = Uri.parse("monjarowidget://$uniqueTag")
                putExtra(EXTRA_TARGET, target.name)
                putExtra(EXTRA_RELAY_ACTION, action)
                if (extras != null) putExtras(extras)
            }
            return PendingIntent.getForegroundService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
