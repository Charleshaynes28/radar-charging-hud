package com.tuapp.radarcharger

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat

class ChargingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var radarView: RadarChargingView? = null
    private var isOverlayAttached = false

    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable = object : Runnable {
        override fun run() {
            val view = radarView
            if (view != null && isOverlayAttached) {
                view.telemetry = BatteryTelemetryReader.read(this@ChargingOverlayService)
                handler.postDelayed(this, 2000)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> showOverlayIfLocked()
                Intent.ACTION_USER_PRESENT -> removeOverlay()
                Intent.ACTION_SCREEN_ON -> {
                    if (!isDeviceLocked()) {
                        removeOverlay()
                    }
                }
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
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenReceiver, filter)
        }

        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isInteractive || isDeviceLocked()) {
            showOverlayIfLocked()
        }
    }

    private fun isDeviceLocked(): Boolean {
        val km = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        return km.isKeyguardLocked
    }

    private fun showOverlayIfLocked() {
        if (isOverlayAttached || !HudPrefs.isOverlayEnabled(this)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            return
        }

        val view = RadarChargingView(this).apply {
            telemetry = BatteryTelemetryReader.read(this@ChargingOverlayService)
            showRadar = HudPrefs.showRadar(this@ChargingOverlayService)
            showPercent = HudPrefs.showPercent(this@ChargingOverlayService)
            showMode = HudPrefs.showMode(this@ChargingOverlayService)
            showTime = HudPrefs.showTime(this@ChargingOverlayService)
            showVoltage = HudPrefs.showVoltage(this@ChargingOverlayService)
            showWatts = HudPrefs.showWatts(this@ChargingOverlayService)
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

        windowManager.addView(view, params)
        radarView = view
        isOverlayAttached = true
        handler.removeCallbacks(updateRunnable)
        handler.post(updateRunnable)
    }

    private fun removeOverlay() {
        handler.removeCallbacks(updateRunnable)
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

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Radar Charging HUD activo")
            .setContentText("Monitoreando carga en segundo plano")
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    override fun onDestroy() {
        removeOverlay()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

