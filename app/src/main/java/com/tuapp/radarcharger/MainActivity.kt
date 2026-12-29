package com.tuapp.radarcharger

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var permissionButton: Button
    private var powerReceiver: BroadcastReceiver? = null
    private var wasCharging = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermissionIfNeeded()

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 64, 44, 64)
        }
        root.addView(container)

        container.addView(TextView(this).apply {
            text = "Radar Charging HUD (v2)"
            setTextColor(Color.parseColor("#00FF66"))
            textSize = 24f
            setPadding(0, 0, 0, 12)
        })

        statusText = TextView(this).apply {
            textSize = 14f
            setPadding(0, 0, 0, 24)
        }
        container.addView(statusText)

        fun addToggle(
            baseLabel: String,
            getter: () -> Boolean,
            setter: (Boolean) -> Unit,
            extraAction: ((Boolean) -> Unit)? = null
        ) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 14, 0, 14)
                isClickable = true
                isFocusable = true
            }

            val labelView = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                textSize = 16f
            }

            val sw = Switch(this).apply {
                showText = true
                textOn = "ON"
                textOff = "OFF"
                thumbTintList = ColorStateList.valueOf(Color.WHITE)
                trackTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Color.parseColor("#00FF66"), Color.parseColor("#444444"))
                )
            }

            fun render(value: Boolean) {
                sw.setOnCheckedChangeListener(null)
                sw.isChecked = value
                labelView.text = if (value) "$baseLabel  [ON]" else "$baseLabel  [OFF]"
                labelView.setTextColor(if (value) Color.parseColor("#00FF66") else Color.parseColor("#888888"))
                sw.setOnCheckedChangeListener { _, checked ->
                    setter(checked)
                    render(checked)
                    extraAction?.invoke(checked)
                }
            }

            render(getter())

            row.setOnClickListener {
                val next = !sw.isChecked
                setter(next)
                render(next)
                extraAction?.invoke(next)
            }

            row.addView(labelView)
            row.addView(sw)
            container.addView(row)
        }

        addToggle(
            baseLabel = "Activar en bloqueo al cargar",
            getter = { HudPrefs.isOverlayEnabled(this) },
            setter = { HudPrefs.setOverlayEnabled(this, it) },
            extraAction = { enabled ->
                val svc = Intent(this, ChargingOverlayService::class.java)
                if (!enabled) {
                    stopService(svc)
                } else if (isChargingNow()) {
                    startServiceSafe()
                }
            }
        )

        addToggle("Mostrar radar circular", { HudPrefs.showRadar(this) }, { HudPrefs.setShowRadar(this, it) })
        addToggle("Mostrar porcentaje y barra", { HudPrefs.showPercent(this) }, { HudPrefs.setShowPercent(this, it) })
        addToggle("Mostrar modo de carga", { HudPrefs.showMode(this) }, { HudPrefs.setShowMode(this, it) })
        addToggle("Mostrar tiempo restante", { HudPrefs.showTime(this) }, { HudPrefs.setShowTime(this, it) })
        addToggle("Mostrar voltaje (V)", { HudPrefs.showVoltage(this) }, { HudPrefs.setShowVoltage(this, it) })
        addToggle("Mostrar vatios (W)", { HudPrefs.showWatts(this) }, { HudPrefs.setShowWatts(this, it) })

        permissionButton = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 28 }
            setOnClickListener { openOverlayPermissionScreen() }
        }
        container.addView(permissionButton)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            container.addView(Button(this).apply {
                text = "Permiso: Pantalla completa en notificación"
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 14 }
                setOnClickListener {
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (_: Exception) {
                        Toast.makeText(this@MainActivity, "Revisa Notificaciones en Ajustes", Toast.LENGTH_SHORT).show()
                    }
                }
            })
        }

        container.addView(Button(this).apply {
            text = "Iniciar servicio de carga ahora"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14 }
            setOnClickListener {
                HudPrefs.setOverlayEnabled(this@MainActivity, true)
                startServiceSafe()
            }
        })

        container.addView(Button(this).apply {
            text = "Vista previa del radar"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14 }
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

    override fun onStart() {
        super.onStart()
        wasCharging = isChargingNow()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val chargingNow = isChargingNow()
                if (chargingNow && !wasCharging && HudPrefs.isOverlayEnabled(context)) {
                    startServiceSafe()
                }
                wasCharging = chargingNow
            }
        }
        powerReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStop() {
        powerReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
            }
        }
        powerReceiver = null
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
    }

    private fun isChargingNow(): Boolean {
        val telemetry = BatteryTelemetryReader.read(this)
        if (telemetry.isCharging) return true
        val statusIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun startServiceSafe() {
        ContextCompat.startForegroundService(this, Intent(this, ChargingOverlayService::class.java))
        Toast.makeText(this, "Servicio iniciado", Toast.LENGTH_SHORT).show()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001)
            }
        }
    }

    private fun refreshPermissionStatus() {
        val overlayOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        val notifOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val nm = getSystemService(NotificationManager::class.java)
        val fsiOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || nm.canUseFullScreenIntent()

        statusText.text = "Overlay: ${if (overlayOk) "OK" else "NO"} | Notif: ${if (notifOk) "OK" else "NO"} | FSI: ${if (fsiOk) "OK" else "NO"}"
        statusText.setTextColor(if (notifOk) Color.parseColor("#00FF66") else Color.parseColor("#FF6666"))
        permissionButton.text = if (overlayOk) "Permiso overlay concedido (ajustar)" else "Permiso: Mostrar encima de otras apps"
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

