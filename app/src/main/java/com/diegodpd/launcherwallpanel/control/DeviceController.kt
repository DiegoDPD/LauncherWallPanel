package com.diegodpd.launcherwallpanel.control

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.diegodpd.launcherwallpanel.BuildConfig
import com.diegodpd.launcherwallpanel.admin.WallPanelDeviceAdminReceiver
import com.diegodpd.launcherwallpanel.data.WallPanelPrefs
import com.diegodpd.launcherwallpanel.ui.MainActivity
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.roundToInt

class DeviceController(private val context: Context) {
    private val appContext = context.applicationContext
    private val prefs = WallPanelPrefs(appContext)
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun isDeviceAdminEnabled(): Boolean =
        dpm.isAdminActive(WallPanelDeviceAdminReceiver.componentName(appContext))

    fun canWriteSettings(): Boolean = Settings.System.canWrite(appContext)

    fun isScreenOn(): Boolean = powerManager.isInteractive

    fun getBrightnessPercent(): Int {
        return try {
            val raw = Settings.System.getInt(
                appContext.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS
            )
            ((raw / 255.0) * 100.0).roundToInt().coerceIn(0, 100)
        } catch (_: Exception) {
            prefs.savedBrightnessPercent.coerceIn(0, 100)
        }
    }

    fun setBrightnessPercent(percent: Int): Boolean {
        val clamped = percent.coerceIn(0, 100)
        prefs.savedBrightnessPercent = clamped
        val value255 = ((clamped / 100.0) * 255.0).roundToInt().coerceIn(1, 255)

        var systemApplied = false
        if (canWriteSettings()) {
            try {
                Settings.System.putInt(
                    appContext.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(
                    appContext.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    value255
                )
                systemApplied = true
            } catch (_: Exception) {
                systemApplied = false
            }
        }
        WallPanelBus.dispatch(WallPanelCommand.SetBrightness(clamped))
        return systemApplied
    }

    /**
     * Turns off / locks screen immediately if DeviceAdmin is active.
     * Otherwise falls back to a pure-black overlay + minimum brightness.
     * Returns the method used ("device_admin" or "black_overlay").
     */
    fun turnScreenOff(): String {
        return if (isDeviceAdminEnabled()) {
            try {
                dpm.lockNow()
                "device_admin"
            } catch (_: Exception) {
                WallPanelBus.dispatch(WallPanelCommand.SetBlackOverlay(true))
                "black_overlay"
            }
        } else {
            WallPanelBus.dispatch(WallPanelCommand.SetBlackOverlay(true))
            "black_overlay"
        }
    }

    /**
     * Wakes the screen and brings MainActivity to the foreground.
     */
    @Suppress("DEPRECATION")
    fun turnScreenOn() {
        try {
            val wakeLock = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "LauncherWallPanel:WakeScreen"
            )
            wakeLock.acquire(5_000L)
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        } catch (_: Exception) {
        }

        WallPanelBus.dispatch(WallPanelCommand.SetBlackOverlay(false))
        WallPanelBus.dispatch(WallPanelCommand.WakeScreen)

        val intent = Intent(appContext, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
            putExtra(MainActivity.EXTRA_WAKE_UP, true)
        }
        appContext.startActivity(intent)
    }

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress ?: continue
                    }
                }
            }
        } catch (_: Exception) {
        }
        return "0.0.0.0"
    }

    fun buildStatusJson(
        motionDetected: Boolean,
        lastMotionTimestampMs: Long,
        cameraActive: Boolean,
        lastMotionScore: Double
    ): JSONObject {
        val batteryIntent = appContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargeType = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "ac"
            BatteryManager.BATTERY_PLUGGED_USB -> "usb"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
            else -> "none"
        }

        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = tempTenths / 10.0

        val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiRssi = try {
            wifiManager?.connectionInfo?.rssi ?: 0
        } catch (_: Exception) {
            0
        }

        return JSONObject().apply {
            put("app", "LauncherWallPanel")
            put("version", BuildConfig.VERSION_NAME)
            put("device_id", prefs.deviceId)
            put("manufacturer", Build.MANUFACTURER)
            put("model", Build.MODEL)
            put("android_version", Build.VERSION.RELEASE)
            put("ip_address", getLocalIpAddress())
            put("port", prefs.serverPort)
            put("battery_level", batteryPct)
            put("is_charging", isCharging)
            put("charge_type", chargeType)
            put("battery_temp_c", batteryTempC)
            put("screen_on", isScreenOn() && !WallPanelState.blackOverlayActive)
            put("screen_interactive", isScreenOn())
            put("black_overlay", WallPanelState.blackOverlayActive)
            put("brightness", getBrightnessPercent())
            put("keep_screen_on", prefs.keepScreenOn)
            put("current_url", WallPanelState.currentUrl.ifBlank { prefs.dashboardUrl })
            put("device_admin_enabled", isDeviceAdminEnabled())
            put("write_settings_enabled", canWriteSettings())
            put("wifi_rssi", wifiRssi)
            put("motion_enabled", prefs.motionEnabled)
            put("motion_sensitivity", prefs.motionSensitivity)
            put("motion_wake_screen", prefs.motionWakeScreen)
            put("auto_off_enabled", prefs.autoOffEnabled)
            put("auto_off_minutes", prefs.autoOffMinutes)
            put("auto_dim_enabled", prefs.autoDimEnabled)
            put("auto_dim_minutes", prefs.autoDimMinutes)
            put("auto_dim_level", prefs.autoDimLevel)
            put("is_dimmed", WallPanelState.isDimmed)
            put("motion_camera_active", cameraActive)
            put("motion_detected", motionDetected)
            put("last_motion_ts", lastMotionTimestampMs)
            put("motion_score", (lastMotionScore * 100.0).roundToInt() / 100.0)
        }
    }
}
