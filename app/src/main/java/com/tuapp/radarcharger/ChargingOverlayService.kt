package com.tuapp.radarcharger

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class ChargingOverlayService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var isReceiverRegistered = false
    private var missCount = 0
    private var lastActivityLaunchMs = 0L
    private var userDismissedThisSession = false

    private var windowManager: WindowManager? = null
    private var overlayView: RadarChargingView? = null
    private var isOverlayAttached = false

    private val loopRunnable = object : Runnable {
        override fun run() {
            if (!HudPrefs.isOverlayEnabled(this@ChargingOverlayService)) {
                removeOverlay()
                stopSelf()
                return
            }

            val charging = isChargingNow()
            if (!charging) {
                missCount++
                if (missCount >= 3) {
                    removeOverlay()
                    stopSelf()
                    return
                }
            } else {
                missCount = 0
                if (isOverlayAttached) {
                    overlayView?.telemetry = BatteryTelemetryReader.read(this@ChargingOverlayService)
                } else if (!userDismissedThisSession && isLockedOrOff()) {
                    presentRadar(forceActivity = false)
                }
            }
            handler.postDelayed(this, 2500L)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    if (HudPrefs.isOverlayEnabled(context)) {
                        missCount = 0
                        userDismissedThisSession = false
                        startForegroundNotification(charging = true)
                        presentRadar(forceActivity = true)
                    }
                }

                Intent.ACTION_POWER_DISCONNECTED -> {
                    userDismissedThisSession = false
                    removeOverlay()
                    stopSelf()
                }

                Intent.ACTION_SCREEN_OFF -> {
                    if (HudPrefs.isOverlayEnabled(context) && isChargingNow()) {
                        userDismissedThisSession = false
                        presentRadar(forceActivity = true)
                    }
                }

                Intent.ACTION_USER_PRESENT -> {
                    userDismissedThisSession = true
                    removeOverlay()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        if (!HudPrefs.isOverlayEnabled(this)) {
            stopSelf()
            return
        }

        val charging = isChargingNow()
        startForegroundNotification(charging = charging)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        isReceiverRegistered = true

        if (charging) {
            presentRadar(forceActivity = true)
        }

        handler.removeCallbacks(loopRunnable)
        handler.postDelayed(loopRunnable, 2500L)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val enabled = HudPrefs.isOverlayEnabled(this)
        val chargingNow = isChargingNow()
        val extraConnected = intent?.getBooleanExtra(EXTRA_POWER_CONNECTED, chargingNow) ?: chargingNow
        val triggerRadar = intent?.getBooleanExtra(EXTRA_TRIGGER_RADAR, false) ?: false

        startForegroundNotification(charging = extraConnected || chargingNow)

        if (!enabled) {
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!extraConnected && !chargingNow) {
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }

        missCount = 0
        if (triggerRadar) {
            userDismissedThisSession = false
            presentRadar(forceActivity = true)
        } else if (!userDismissedThisSession && isLockedOrOff()) {
            presentRadar(forceActivity = false)
        }

        return START_STICKY
    }

    private fun isChargingNow(): Boolean {
        val telemetry = BatteryTelemetryReader.read(this)
        if (telemetry.isCharging) return true
        val statusIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun isLockedOrOff(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        return !pm.isInteractive || km.isKeyguardLocked
    }

    private fun presentRadar(forceActivity: Boolean) {
        val canAttachOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

        if (canAttachOverlay) {
            attachWindowOverlay()
            if (isOverlayAttached) return
        }

        val now = System.currentTimeMillis()
        if (forceActivity || now - lastActivityLaunchMs > 6000L) {
            lastActivityLaunchMs = now
            openLockRadar()
        }
    }

    private fun attachWindowOverlay() {
        val wm = windowManager ?: return
        val telemetry = BatteryTelemetryReader.read(this)

        if (isOverlayAttached && overlayView != null) {
            overlayView?.telemetry = telemetry
            return
        }

        val view = RadarChargingView(this).apply {
            this.telemetry = telemetry
            showRadar = HudPrefs.showRadar(this@ChargingOverlayService)
            showPercent = HudPrefs.showPercent(this@ChargingOverlayService)
            showMode = HudPrefs.showMode(this@ChargingOverlayService)
            showTime = HudPrefs.showTime(this@ChargingOverlayService)
            showVoltage = HudPrefs.showVoltage(this@ChargingOverlayService)
            showWatts = HudPrefs.showWatts(this@ChargingOverlayService)
            setOnClickListener {
                userDismissedThisSession = true
                removeOverlay()
            }
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            wm.addView(view, params)
            overlayView = view
            isOverlayAttached = true
        } catch (_: Exception) {
            overlayView = null
            isOverlayAttached = false
        }
    }

    private fun removeOverlay() {
        val wm = windowManager
        val view = overlayView
        if (wm != null && view != null && isOverlayAttached) {
            try {
                wm.removeView(view)
            } catch (_: IllegalArgumentException) {
            }
        }
        overlayView = null
        isOverlayAttached = false
    }

    private fun openLockRadar() {
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun startForegroundNotification(charging: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Radar Charging HUD",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Muestra el radar de carga en pantalla de bloqueo"
            }
            nm.createNotificationChannel(channel)
        }

        val fullScreenIntent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val fullScreenPending = PendingIntent.getActivity(
            this,
            10,
            fullScreenIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val hasNotifPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Radar Charging HUD")
            .setContentText(
                when {
                    !hasNotifPerm -> "Activa permiso de notificaciones en Ajustes"
                    charging -> "Cargando: radar listo para bloqueo"
                    else -> "Monitor en espera"
                }
            )
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentIntent(fullScreenPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)

        val canUseFullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            nm.canUseFullScreenIntent()
        if (canUseFullScreen && charging) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }

        startForeground(NOTIFICATION_ID, builder.build())
    }

    override fun onDestroy() {
        handler.removeCallbacks(loopRunnable)
        removeOverlay()
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
            isReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "radar_charging_hud_v2"
        private const val NOTIFICATION_ID = 1001

        const val EXTRA_POWER_CONNECTED = "extra_power_connected"
        const val EXTRA_TRIGGER_RADAR = "extra_trigger_radar"

        fun postLaunchNotification(context: Context) {
            val appContext = context.applicationContext
            val nm = appContext.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Radar Charging HUD",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Muestra el radar de carga en pantalla de bloqueo"
            }
            nm.createNotificationChannel(channel)

            val activityIntent = Intent(appContext, LockOverlayActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                10,
                activityIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setContentTitle("Radar Charging HUD")
                .setContentText("Conectado: toca para mostrar el HUD")
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .apply {
                    if (
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                        nm.canUseFullScreenIntent()
                    ) {
                        setFullScreenIntent(pendingIntent, true)
                    }
                }
                .build()

            nm.notify(NOTIFICATION_ID, notification)
        }

        fun cancelLaunchNotification(context: Context) {
            context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        }
    }
}
