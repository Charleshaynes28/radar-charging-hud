package com.tuapp.radarcharger

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 64)
        }
        root.addView(container)

        fun addTitle(text: String) {
            container.addView(TextView(this).apply {
                this.text = text
                setTextColor(Color.parseColor("#00FF66"))
                textSize = 22f
                setPadding(0, 0, 0, 32)
            })
        }

        fun addSwitch(label: String, initial: Boolean, onChange: (Boolean) -> Unit) {
            container.addView(Switch(this).apply {
                text = label
                isChecked = initial
                setTextColor(Color.WHITE)
                textSize = 16f
                setPadding(0, 20, 0, 20)
                setOnCheckedChangeListener { _, checked -> onChange(checked) }
            })
        }

        addTitle("Radar Charging HUD")

        addSwitch("Activar en pantalla de bloqueo al cargar", HudPrefs.isOverlayEnabled(this)) { enabled ->
            HudPrefs.setOverlayEnabled(this, enabled)
            val svc = Intent(this, ChargingOverlayService::class.java)
            if (enabled) {
                ContextCompat.startForegroundService(this, svc)
            } else {
                stopService(svc)
            }
        }

        addSwitch("Mostrar radar circular", HudPrefs.showRadar(this)) {
            HudPrefs.setShowRadar(this, it)
        }
        addSwitch("Mostrar porcentaje y barra", HudPrefs.showPercent(this)) {
            HudPrefs.setShowPercent(this, it)
        }
        addSwitch("Mostrar modo de carga", HudPrefs.showMode(this)) {
            HudPrefs.setShowMode(this, it)
        }
        addSwitch("Mostrar tiempo restante", HudPrefs.showTime(this)) {
            HudPrefs.setShowTime(this, it)
        }
        addSwitch("Mostrar voltaje (V)", HudPrefs.showVoltage(this)) {
            HudPrefs.setShowVoltage(this, it)
        }
        addSwitch("Mostrar vatios (W)", HudPrefs.showWatts(this)) {
            HudPrefs.setShowWatts(this, it)
        }

        container.addView(Button(this).apply {
            text = "Permiso: Mostrar encima de otras apps"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        })

        container.addView(Button(this).apply {
            text = "Vista previa del radar"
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

        setContentView(root)
    }
}
