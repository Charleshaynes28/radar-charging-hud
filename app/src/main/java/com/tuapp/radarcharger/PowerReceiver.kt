package com.tuapp.radarcharger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat

class PowerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()

        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "RadarCharger:PowerReceiverWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(10_000L)
        }

        try {
            when (action) {
                Intent.ACTION_POWER_CONNECTED,
                "android.intent.action.ACTION_POWER_CONNECTED" -> {
                    if (HudPrefs.isOverlayEnabled(context)) {
                        startServiceWithExtra(context, powerConnected = true)
                    }
                }

                Intent.ACTION_POWER_DISCONNECTED,
                "android.intent.action.ACTION_POWER_DISCONNECTED" -> {
                    startServiceWithExtra(context, powerConnected = false)
                }

                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED -> {
                    if (HudPrefs.isOverlayEnabled(context) && isChargingNow(context)) {
                        startServiceWithExtra(context, powerConnected = true)
                    }
                }
            }
        } finally {
            try {
                if (wakeLock.isHeld) wakeLock.release()
            } catch (_: Exception) {
            }
            pendingResult.finish()
        }
    }

    private fun startServiceWithExtra(context: Context, powerConnected: Boolean) {
        val svcIntent = Intent(context, ChargingOverlayService::class.java).apply {
            putExtra(ChargingOverlayService.EXTRA_POWER_CONNECTED, powerConnected)
            putExtra(ChargingOverlayService.EXTRA_TRIGGER_RADAR, powerConnected)
        }
        try {
            ContextCompat.startForegroundService(context, svcIntent)
        } catch (_: Exception) {
        }
    }

    private fun isChargingNow(context: Context): Boolean {
        val telemetry = BatteryTelemetryReader.read(context)
        if (telemetry.isCharging) return true
        val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }
}
