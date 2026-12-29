package com.tuapp.radarcharger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat

class PowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val svcIntent = Intent(context, ChargingOverlayService::class.java)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (!HudPrefs.isOverlayEnabled(context)) return
                if (!isChargingNow(context) && intent.action == Intent.ACTION_POWER_CONNECTED) return
                try {
                    ContextCompat.startForegroundService(context, svcIntent)
                } catch (_: Exception) {
                    val trigger = Intent(context, ChargeTriggerActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    }
                    try {
                        context.startActivity(trigger)
                    } catch (_: Exception) {
                    }
                }
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                try {
                    context.stopService(svcIntent)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun isChargingNow(context: Context): Boolean {
        val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }
}

