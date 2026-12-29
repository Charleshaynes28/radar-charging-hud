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
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class ChargingOverlayService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var isReceiverRegistered = false
    private var missCount = 0

    private val loopRunnable = object : Runnable {
        override fun run() {
            if (!HudPrefs.isOverlayEnabled(this@ChargingOverlayService)) {
                stopSelf()
                return
            }

            val charging = isChargingNow()
            if (!charging) {
                missCount++
                if (missCount >= 3) {
                    stopSelf()
                    return
                }
            } else {
                missCount = 0
                if (isLockedOrOff()) {
                    openLockRadar()
                }
            }
            handler.postDelayed(this, 2500)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    if (HudPrefs.isOverlayEnabled(context)) {
                        missCount = 0
                        if (isLockedOrOff()) {
                            openLockRadar()
                        }
                    }
                }
                Intent.ACTION_POWER_DISCONNECTED -> stopSelf()
                Intent.ACTION_SCREEN_OFF -> {
                    if (HudPrefs.isOverlayEnabled(context) && isChargingNow()) {
                        openLockRadar()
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

        startForegroundNotification()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        isReceiverRegistered = true

        if (isChargingNow() && isLockedOrOff()) {
            openLockRadar()
        }

        handler.post(loopRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!HudPrefs.isOverlayEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (isChargingNow() && isLockedOrOff()) {
            openLockRadar()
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

    private fun openLockRadar() {
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_HISTORY or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun startForegroundNotification() {
        val channelId = "radar_charging_hud_v2"
        val nm = getSystemService(NotificationManager::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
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
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val fullScreenPending = PendingIntent.getActivity(this, 10, fullScreenIntent, flags)

        val hasNotifPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

        val builder = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Radar Charging HUD")
            .setContentText(
                if (hasNotifPerm) "Cargando: radar listo para bloqueo"
                else "Activa permiso de notificaciones en Ajustes"
            )
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentIntent(fullScreenPending)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)

        val canUseFullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            nm.canUseFullScreenIntent()
        if (canUseFullScreen) {
            builder.setFullScreenIntent(fullScreenPending, true)
        }

        startForeground(1001, builder.build())
    }

    override fun onDestroy() {
        handler.removeCallbacks(loopRunnable)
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
}
