package com.tuapp.radarcharger

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlin.math.abs

data class BatteryTelemetry(
    val percentage: Int,
    val voltageV: Float,
    val wattsW: Float,
    val chargingMode: String,
    val timeRemainingText: String,
    val isCharging: Boolean
)

object BatteryTelemetryReader {
    fun read(context: Context): BatteryTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = voltageMv / 1000f

        val rawCurrent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val absCurrent = abs(rawCurrent)
        val currentA = if (absCurrent > 10_000) absCurrent / 1_000_000f else absCurrent / 1_000f
        val watts = if (isCharging) voltageV * currentA else 0f

        val mode = when {
            !isCharging -> "SIN CARGA"
            pct >= 100 -> "COMPLETA"
            watts >= 25f -> "ULTRA RÁPIDA"
            watts >= 12f -> "RÁPIDA"
            else -> "NORMAL"
        }

        var remainingText = "--:--"
        if (pct >= 100) {
            remainingText = "LISTA"
        } else if (isCharging && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val msRemaining = batteryManager.computeChargeTimeRemaining()
            if (msRemaining > 0) {
                val totalMin = (msRemaining / 60_000L).toInt()
                val h = totalMin / 60
                val m = totalMin % 60
                remainingText = if (h > 0) "${h}h ${m}m" else "${m}m"
            }
        }

        return BatteryTelemetry(
            percentage = pct,
            voltageV = voltageV,
            wattsW = watts,
            chargingMode = mode,
            timeRemainingText = remainingText,
            isCharging = isCharging
        )
    }
}
