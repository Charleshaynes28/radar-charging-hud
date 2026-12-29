package com.tuapp.radarcharger

import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService

class RadarDreamService : DreamService() {

    private lateinit var radarView: RadarChargingView
    private val handler = Handler(Looper.getMainLooper())

    private val updateRunnable = object : Runnable {
        override fun run() {
            radarView.telemetry = BatteryTelemetryReader.read(this@RadarDreamService)
            handler.postDelayed(this, 2000)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        radarView = RadarChargingView(this)
        setContentView(radarView)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        handler.post(updateRunnable)
    }

    override fun onDreamingStopped() {
        super.onDreamingStopped()
        handler.removeCallbacks(updateRunnable)
    }
}
