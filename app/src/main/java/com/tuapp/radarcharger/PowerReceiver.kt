package com.tuapp.radarcharger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class PowerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val serviceIntent = Intent(context, ChargingOverlayService::class.java)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                if (HudPrefs.isOverlayEnabled(context)) {
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                context.stopService(serviceIntent)
            }
        }
    }
}
