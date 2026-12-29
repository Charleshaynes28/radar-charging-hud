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

    private lateinit var windowManager: WindowManager
    private var radarView: RadarChargingView? = null
    private var isOverlayAttached = false
    private var isReceiverRegistered = false
    private var emptyChecks = 0

    private val handler = Handler(Looper.getMainLooper())

    private val checkRunnable = object : Runnable {
        override fun run() {
            if (!HudPrefs.isOverlayEnabled(this@ChargingOverlayService)) {
                stopSelf()
                return
            }

            val telemetry = BatteryTelemetryReader.read(this@ChargingOverlayService)
            val charging = telemetry.isCharging || isBatteryChargingSticky()

            if (!charging) {
                emptyChecks++
                if (emptyChecks >= 3) {
                    stopSelf()
                    return
                }
            } else {
                emptyChecks = 0
            }

            if (charging && isDeviceLockedOrScreenOff()) {
                showOverlayIfPermitted(telemetry)
            } else {
                removeOverlay()
            }

            radarView?.telemetry = telemetry
            handler.postDelayed(this, 2000)
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_DISCONNECTED -> stopSelf()
                Intent.ACTION_SCREEN_OFF -> {
                    val telemetry = BatteryTelemetryReader.read(context)
                    if (HudPrefs.isOverlayEnabled(context) && (telemetry.isCharging || isBatteryChargingSticky())) {
                        showOverlayIfPermitted(telemetry)
                    }
                }
                Intent.ACTION_USER_PRESENT -> removeOverlay()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!HudPrefs.isOverlayEnabled(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }

        ContextCompat.registerReceiver(
            this,
            systemReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        isReceiverRegistered = true

        handler.post(checkRunnable)
    }

    private fun isBatteryChargingSticky(): Boolean {
        val batteryStatus = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun isDeviceLockedOrScreenOff(): Boolean {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        return !pm.isInteractive || km.isKeyguardLocked
    }

    private fun showOverlayIfPermitted(telemetry: BatteryTelemetry) {
        if (!HudPrefs.isOverlayEnabled(this)) {
            removeOverlay()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            return
        }

        if (isOverlayAttached && radarView != null) {
            radarView?.applyPrefsAndTelemetry(telemetry)
            return
        }

        val view = RadarChargingView(this).apply {
            applyPrefsAndTelemetry(telemetry)
            setOnClickListener { removeOverlay() }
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
            windowManager.addView(view, params)
            radarView = view
            isOverlayAttached = true
        } catch (_: Exception) {
            radarView = null
            isOverlayAttached = false
        }
    }

    private fun RadarChargingView.applyPrefsAndTelemetry(telemetry: BatteryTelemetry) {
        this.telemetry = telemetry
        this.showRadar = HudPrefs.showRadar(this@ChargingOverlayService)
        this.showPercent = HudPrefs.showPercent(this@ChargingOverlayService)
        this.showMode = HudPrefs.showMode(this@ChargingOverlayService)
        this.showTime = HudPrefs.showTime(this@ChargingOverlayService)
        this.showVoltage = HudPrefs.showVoltage(this@ChargingOverlayService)
        this.showWatts = HudPrefs.showWatts(this@ChargingOverlayService)
    }

    private fun removeOverlay() {
        val view = radarView
        if (view != null && isOverlayAttached) {
            try {
                windowManager.removeView(view)
            } catch (_: IllegalArgumentException) {
            }
        }
        radarView = null
        isOverlayAttached = false
    }

    private fun startAsForeground() {
        val channelId = "radar_charging_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Radar Charging HUD",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, openIntent, pendingFlags)

        val hasNotifPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Radar Charging HUD activo")
            .setContentText(
                if (hasNotifPerm) "Monitoreando carga y bloqueo"
                else "Activa permiso de notificaciones para ver estado"
            )
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    override fun onDestroy() {
        handler.removeCallbacks(checkRunnable)
        removeOverlay()
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(systemReceiver)
            } catch (_: IllegalArgumentException) {
            }
            isReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

