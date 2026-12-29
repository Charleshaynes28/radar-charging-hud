package com.tuapp.radarcharger

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var permissionButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 64, 44, 64)
        }
        root.addView(container)

        container.addView(TextView(this).apply {
            text = "Radar Charging HUD"
            setTextColor(Color.parseColor("#00FF66"))
            textSize = 24f
            setPadding(0, 0, 0, 12)
        })

        statusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, 24)
        }
        container.addView(statusText)

        fun addToggle(baseLabel: String, initial: Boolean, onChange: (Boolean) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 14, 0, 14)
            }

            val labelView = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                textSize = 16f
            }

            val sw = Switch(this).apply {
                isChecked = initial
                showText = true
                textOn = "ON"
                textOff = "OFF"
                thumbTintList = ColorStateList.valueOf(Color.WHITE)
                trackTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Color.parseColor("#00FF66"), Color.parseColor("#444444"))
                )
            }

            fun renderState(enabled: Boolean) {
                labelView.text = if (enabled) "$baseLabel  [ON]" else "$baseLabel  [OFF]"
                labelView.setTextColor(if (enabled) Color.parseColor("#00FF66") else Color.parseColor("#888888"))
            }

            renderState(initial)

            sw.setOnCheckedChangeListener { _, checked ->
                renderState(checked)
                onChange(checked)
            }

            row.addView(labelView)
            row.addView(sw)
            container.addView(row)
        }

        addToggle("Activar en bloqueo al cargar", HudPrefs.isOverlayEnabled(this)) { enabled ->
            HudPrefs.setOverlayEnabled(this, enabled)
            val svc = Intent(this, ChargingOverlayService::class.java)
            if (enabled) {
                ContextCompat.startForegroundService(this, svc)
            } else {
                stopService(svc)
            }
        }

        addToggle("Mostrar radar circular", HudPrefs.showRadar(this)) {
            HudPrefs.setShowRadar(this, it)
        }
        addToggle("Mostrar porcentaje y barra", HudPrefs.showPercent(this)) {
            HudPrefs.setShowPercent(this, it)
        }
        addToggle("Mostrar modo de carga", HudPrefs.showMode(this)) {
            HudPrefs.setShowMode(this, it)
        }
        addToggle("Mostrar tiempo restante", HudPrefs.showTime(this)) {
            HudPrefs.setShowTime(this, it)
        }
        addToggle("Mostrar voltaje (V)", HudPrefs.showVoltage(this)) {
            HudPrefs.setShowVoltage(this, it)
        }
        addToggle("Mostrar vatios (W)", HudPrefs.showWatts(this)) {
            HudPrefs.setShowWatts(this, it)
        }

        permissionButton = Button(this).apply {
            setOnClickListener { openOverlayPermissionScreen() }
        }
        container.addView(LinearLayout.LayoutParams.WRAP_CONTENT.let {
            permissionButton.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 28 }
            }
        })

        container.addView(Button(this).apply {
            text = "Vista previa del radar"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16 }
            setOnClickListener {
                val preview = RadarChargingView(this@MainActivity).apply {
                    telemetry = BatteryTelemetryReader.read(this@MainActivity)
                    showRadar = HudPrefs.showRadar(this@MainActivity)
                    showPercent = HudPrefs.showPercent(this@MainActivity)
                    showMode = HudPrefs.showMode(this@MainActivity)
                    showTime = HudPrefs.showTime(this@MainActivity)
                    showVoltage = HudPrefs.showVoltage(this@MainActivity)
                    showWatts = HudPrefs.showWatts(this@MainActivity)
                    setOnClickListener { recreate() }
                }
                setContentView(preview)
            }
        })

        refreshPermissionStatus()
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
    }

    private fun refreshPermissionStatus() {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        if (granted) {
            statusText.text = "Permiso overlay: ACTIVADO"
            statusText.setTextColor(Color.parseColor("#00FF66"))
            permissionButton.text = "Permiso overlay concedido (ajustar)"
        } else {
            statusText.text = "Permiso overlay: NO ACTIVADO"
            statusText.setTextColor(Color.parseColor("#FF6666"))
            permissionButton.text = "Permiso: Mostrar encima de otras apps"
        }
    }

    private fun openOverlayPermissionScreen() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val pkgIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(pkgIntent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }
}

