package com.tuapp.radarcharger

import android.content.Context

object HudPrefs {
    private const val PREFS_NAME = "radar_hud_prefs"
    private const val KEY_ENABLED = "overlay_enabled"
    private const val KEY_SHOW_RADAR = "show_radar"
    private const val KEY_SHOW_PERCENT = "show_percent"
    private const val KEY_SHOW_MODE = "show_mode"
    private const val KEY_SHOW_TIME = "show_time"
    private const val KEY_SHOW_VOLTAGE = "show_voltage"
    private const val KEY_SHOW_WATTS = "show_watts"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var overlayEnabled: Boolean
        get() = true
        set(_) {}

    fun isOverlayEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setOverlayEnabled(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()

    fun showRadar(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_RADAR, true)

    fun setShowRadar(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_RADAR, value).apply()

    fun showPercent(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_PERCENT, true)

    fun setShowPercent(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_PERCENT, value).apply()

    fun showMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_MODE, true)

    fun setShowMode(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_MODE, value).apply()

    fun showTime(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_TIME, true)

    fun setShowTime(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_TIME, value).apply()

    fun showVoltage(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_VOLTAGE, true)

    fun setShowVoltage(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_VOLTAGE, value).apply()

    fun showWatts(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_WATTS, true)

    fun setShowWatts(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_SHOW_WATTS, value).apply()
}
