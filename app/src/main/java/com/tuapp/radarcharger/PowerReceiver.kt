package com.tuapp.radarcharger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

class PowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val serviceIntent = Intent(context, ChargingOverlayService::class.java)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                val canOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
                if (HudPrefs.isOverlayEnabled(context) && canOverlay && isActuallyCharging(context)) {
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                context.stopService(serviceIntent)
            }
        }
    }

    private fun isActuallyCharging(context: Context): Boolean {
        val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }
}
