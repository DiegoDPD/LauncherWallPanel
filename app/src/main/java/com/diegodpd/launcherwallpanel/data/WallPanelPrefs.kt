package com.diegodpd.launcherwallpanel.data

import android.content.Context
import android.content.SharedPreferences

class WallPanelPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var dashboardUrl: String
        get() = prefs.getString(KEY_DASHBOARD_URL, DEFAULT_URL) ?: DEFAULT_URL
        set(value) = prefs.edit().putString(KEY_DASHBOARD_URL, value.trim()).apply()

    var serverPort: Int
        get() = prefs.getInt(KEY_SERVER_PORT, DEFAULT_PORT).coerceIn(1024, 65535)
        set(value) = prefs.edit().putInt(KEY_SERVER_PORT, value.coerceIn(1024, 65535)).apply()

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
        set(value) = prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()

    var startOnBoot: Boolean
        get() = prefs.getBoolean(KEY_START_ON_BOOT, true)
        set(value) = prefs.edit().putBoolean(KEY_START_ON_BOOT, value).apply()

    var motionEnabled: Boolean
        get() = prefs.getBoolean(KEY_MOTION_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_MOTION_ENABLED, value).apply()

    var motionWakeScreen: Boolean
        get() = prefs.getBoolean(KEY_MOTION_WAKE_SCREEN, false)
        set(value) = prefs.edit().putBoolean(KEY_MOTION_WAKE_SCREEN, value).apply()

    var autoOffEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_OFF_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_OFF_ENABLED, value).apply()

    var autoOffMinutes: Int
        get() = prefs.getInt(KEY_AUTO_OFF_MINUTES, DEFAULT_AUTO_OFF_MINUTES).coerceIn(1, 120)
        set(value) = prefs.edit().putInt(KEY_AUTO_OFF_MINUTES, value.coerceIn(1, 120)).apply()

    var autoDimEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DIM_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_DIM_ENABLED, value).apply()

    var autoDimMinutes: Int
        get() = prefs.getInt(KEY_AUTO_DIM_MINUTES, DEFAULT_AUTO_DIM_MINUTES).coerceIn(1, 60)
        set(value) = prefs.edit().putInt(KEY_AUTO_DIM_MINUTES, value.coerceIn(1, 60)).apply()

    var autoDimLevel: Int
        get() = prefs.getInt(KEY_AUTO_DIM_LEVEL, DEFAULT_AUTO_DIM_LEVEL).coerceIn(1, 50)
        set(value) = prefs.edit().putInt(KEY_AUTO_DIM_LEVEL, value.coerceIn(1, 50)).apply()

    /**
     * Sensitivity from 1 (least sensitive) to 100 (most sensitive). Default 50.
     */
    var motionSensitivity: Int
        get() = prefs.getInt(KEY_MOTION_SENSITIVITY, DEFAULT_MOTION_SENSITIVITY).coerceIn(1, 100)
        set(value) = prefs.edit().putInt(KEY_MOTION_SENSITIVITY, value.coerceIn(1, 100)).apply()

    /**
     * Sampling interval in milliseconds (250..5000). Default 600ms to keep CPU/heat minimal.
     */
    var motionIntervalMs: Long
        get() = prefs.getLong(KEY_MOTION_INTERVAL_MS, DEFAULT_MOTION_INTERVAL_MS).coerceIn(250L, 5000L)
        set(value) = prefs.edit().putLong(KEY_MOTION_INTERVAL_MS, value.coerceIn(250L, 5000L)).apply()

    /**
     * Seconds to keep motion_detected=true after last movement (5..300). Default 30s.
     */
    var motionHoldSeconds: Int
        get() = prefs.getInt(KEY_MOTION_HOLD_SECONDS, DEFAULT_MOTION_HOLD_SECONDS).coerceIn(5, 300)
        set(value) = prefs.edit().putInt(KEY_MOTION_HOLD_SECONDS, value.coerceIn(5, 300)).apply()

    var savedBrightnessPercent: Int
        get() = prefs.getInt(KEY_BRIGHTNESS_PERCENT, -1)
        set(value) = prefs.edit().putInt(KEY_BRIGHTNESS_PERCENT, value).apply()

    val deviceId: String
        get() {
            val existing = prefs.getString(KEY_DEVICE_ID, null)
            if (!existing.isNullOrBlank()) return existing
            val generated = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            return generated
        }

    companion object {
        private const val PREFS_NAME = "wallpanel_prefs"
        private const val KEY_DASHBOARD_URL = "dashboard_url"
        private const val KEY_SERVER_PORT = "server_port"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_START_ON_BOOT = "start_on_boot"
        private const val KEY_MOTION_ENABLED = "motion_enabled"
        private const val KEY_MOTION_WAKE_SCREEN = "motion_wake_screen"
        private const val KEY_MOTION_SENSITIVITY = "motion_sensitivity"
        private const val KEY_MOTION_INTERVAL_MS = "motion_interval_ms"
        private const val KEY_MOTION_HOLD_SECONDS = "motion_hold_seconds"
        private const val KEY_AUTO_OFF_ENABLED = "auto_off_enabled"
        private const val KEY_AUTO_OFF_MINUTES = "auto_off_minutes"
        private const val KEY_AUTO_DIM_ENABLED = "auto_dim_enabled"
        private const val KEY_AUTO_DIM_MINUTES = "auto_dim_minutes"
        private const val KEY_AUTO_DIM_LEVEL = "auto_dim_level"
        private const val KEY_BRIGHTNESS_PERCENT = "brightness_percent"
        private const val KEY_DEVICE_ID = "device_id"

        const val DEFAULT_URL = ""
        const val DEFAULT_PORT = 8080
        const val DEFAULT_MOTION_SENSITIVITY = 50
        const val DEFAULT_MOTION_INTERVAL_MS = 600L
        const val DEFAULT_MOTION_HOLD_SECONDS = 30
        const val DEFAULT_AUTO_OFF_MINUTES = 5
        const val DEFAULT_AUTO_DIM_MINUTES = 2
        const val DEFAULT_AUTO_DIM_LEVEL = 15
    }
}
