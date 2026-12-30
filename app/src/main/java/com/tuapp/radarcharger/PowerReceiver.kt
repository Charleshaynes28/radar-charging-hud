package com.tuapp.radarcharger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import androidx.core.content.ContextCompat

class PowerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext

        when (action) {
            Intent.ACTION_POWER_CONNECTED -> {
                if (HudPrefs.isOverlayEnabled(appContext)) {
                    startServiceWithExtra(appContext, powerConnected = true)
                }
            }

            Intent.ACTION_POWER_DISCONNECTED -> {
                val svcIntent = Intent(appContext, ChargingOverlayService::class.java).apply {
                    putExtra(ChargingOverlayService.EXTRA_POWER_CONNECTED, false)
                    putExtra(ChargingOverlayService.EXTRA_TRIGGER_RADAR, false)
                }
                try {
                    appContext.stopService(svcIntent)
                } catch (_: Exception) {
                }
                ChargingOverlayService.cancelLaunchNotification(appContext)
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                if (HudPrefs.isOverlayEnabled(appContext) && isChargingNow(appContext)) {
                    startServiceWithExtra(appContext, powerConnected = true)
                }
            }
        }
    }

    private fun startServiceWithExtra(context: Context, powerConnected: Boolean) {
        val svcIntent = Intent(context, ChargingOverlayService::class.java).apply {
            putExtra(ChargingOverlayService.EXTRA_POWER_CONNECTED, powerConnected)
            putExtra(ChargingOverlayService.EXTRA_TRIGGER_RADAR, powerConnected)
        }
        try {
            ContextCompat.startForegroundService(context, svcIntent)
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo iniciar el servicio desde el evento de carga", e)
            ChargingOverlayService.postLaunchNotification(context)
        }
    }

    private fun isChargingNow(context: Context): Boolean {
        val telemetry = BatteryTelemetryReader.read(context)
        if (telemetry.isCharging) return true

        val statusIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    companion object {
        private const val TAG = "PowerReceiver"
    }
}
