package com.tuapp.radarcharger

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager

class LockOverlayActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var radarView: RadarChargingView

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_POWER_DISCONNECTED || !HudPrefs.isOverlayEnabled(context)) {
                finish()
            }
        }
    }

    private val updateRunnable = object : Runnable {
        override fun run() {
            val telemetry = BatteryTelemetryReader.read(this@LockOverlayActivity)
            if (!HudPrefs.isOverlayEnabled(this@LockOverlayActivity) || !telemetry.isCharging) {
                finish()
                return
            }
            radarView.telemetry = telemetry
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val initialTelemetry = BatteryTelemetryReader.read(this)
        if (!HudPrefs.isOverlayEnabled(this) || !initialTelemetry.isCharging) {
            finish()
            return
        }

        radarView = RadarChargingView(this).apply {
            telemetry = initialTelemetry
            showRadar = HudPrefs.showRadar(this@LockOverlayActivity)
            showPercent = HudPrefs.showPercent(this@LockOverlayActivity)
            showMode = HudPrefs.showMode(this@LockOverlayActivity)
            showTime = HudPrefs.showTime(this@LockOverlayActivity)
            showVoltage = HudPrefs.showVoltage(this@LockOverlayActivity)
            showWatts = HudPrefs.showWatts(this@LockOverlayActivity)
            setOnClickListener { finish() }
        }

        setContentView(radarView)

        val filter = IntentFilter(Intent.ACTION_POWER_DISCONNECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(powerReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(powerReceiver, filter)
        }

        handler.post(updateRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateRunnable)
        try {
            unregisterReceiver(powerReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onDestroy()
    }
}
