package com.diegodpd.launcherwallpanel.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.diegodpd.launcherwallpanel.R
import com.diegodpd.launcherwallpanel.control.DeviceController
import com.diegodpd.launcherwallpanel.control.WallPanelBus
import com.diegodpd.launcherwallpanel.control.WallPanelCommand
import com.diegodpd.launcherwallpanel.control.WallPanelState
import com.diegodpd.launcherwallpanel.data.WallPanelPrefs
import com.diegodpd.launcherwallpanel.motion.CameraMotionDetector
import com.diegodpd.launcherwallpanel.server.LocalHttpServer
import com.diegodpd.launcherwallpanel.server.WallPanelNsdAdvertiser
import com.diegodpd.launcherwallpanel.ui.MainActivity

class WallPanelService : Service() {

    private lateinit var prefs: WallPanelPrefs
    private lateinit var controller: DeviceController
    private lateinit var httpServer: LocalHttpServer
    private lateinit var nsdAdvertiser: WallPanelNsdAdvertiser
    private lateinit var motionDetector: CameraMotionDetector

    private val mainHandler = Handler(Looper.getMainLooper())
    private var brightnessBeforeDim: Int = 80

    private val clearMotionRunnable = Runnable {
        WallPanelState.motionDetected = false
    }

    private val autoDimRunnable = Runnable {
        if (!prefs.autoDimEnabled) return@Runnable
        if (!controller.isScreenOn() || WallPanelState.blackOverlayActive) return@Runnable
        if (!WallPanelState.isDimmed) {
            brightnessBeforeDim = controller.getBrightnessPercent().coerceAtLeast(20)
            WallPanelState.isDimmed = true
            controller.setBrightnessPercent(prefs.autoDimLevel)
        }
    }

    private val autoOffRunnable = Runnable {
        if (!prefs.autoOffEnabled) return@Runnable
        if (controller.isScreenOn() && !WallPanelState.blackOverlayActive) {
            controller.turnScreenOff()
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = WallPanelPrefs(this)
        controller = DeviceController(this)

        motionDetector = CameraMotionDetector(
            context = this,
            prefs = prefs,
            onMotionDetected = { score ->
                WallPanelState.lastMotionScore = score
                WallPanelState.lastMotionTimestampMs = System.currentTimeMillis()
                WallPanelState.motionDetected = true

                mainHandler.removeCallbacks(clearMotionRunnable)
                mainHandler.postDelayed(clearMotionRunnable, prefs.motionHoldSeconds * 1000L)

                mainHandler.post {
                    if (WallPanelState.isDimmed) {
                        WallPanelState.isDimmed = false
                        controller.setBrightnessPercent(brightnessBeforeDim)
                    }
                    if (prefs.motionWakeScreen && (!controller.isScreenOn() || WallPanelState.blackOverlayActive)) {
                        controller.turnScreenOn()
                    }
                    rescheduleIdleTimers()
                }
            },
            onActiveChanged = { active ->
                WallPanelState.cameraActive = active
                WallPanelBus.dispatch(WallPanelCommand.SetCameraIndicator(active))
            }
        )

        httpServer = LocalHttpServer(
            prefs = prefs,
            controller = controller,
            onMotionConfigChanged = {
                mainHandler.post { applyMotionState() }
            }
        )
        nsdAdvertiser = WallPanelNsdAdvertiser(this)

        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat()

        if (!httpServer.isRunning || intent?.action == ACTION_RESTART_SERVER) {
            httpServer.start(prefs.serverPort)
            nsdAdvertiser.register(prefs.deviceId, prefs.serverPort)
        }
        applyMotionState()

        return START_STICKY
    }

    private fun applyMotionState() {
        if (prefs.motionEnabled && motionDetector.hasCameraPermission()) {
            startForegroundCompat()
            motionDetector.start()
        } else {
            motionDetector.stop()
            WallPanelState.motionDetected = false
        }
        rescheduleIdleTimers()
    }

    private fun rescheduleIdleTimers() {
        mainHandler.removeCallbacks(autoDimRunnable)
        mainHandler.removeCallbacks(autoOffRunnable)

        if (!prefs.autoDimEnabled && WallPanelState.isDimmed) {
            WallPanelState.isDimmed = false
            controller.setBrightnessPercent(brightnessBeforeDim)
        }

        if (prefs.autoDimEnabled) {
            mainHandler.postDelayed(autoDimRunnable, prefs.autoDimMinutes * 60_000L)
        }
        if (prefs.autoOffEnabled) {
            mainHandler.postDelayed(autoOffRunnable, prefs.autoOffMinutes * 60_000L)
        }
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val type = if (prefs.motionEnabled && motionDetector.hasCameraPermission()) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ip = controller.getLocalIpAddress()
        val motionLabel = if (prefs.motionEnabled) " · Cámara ON" else ""
        val text = "HTTP http://$ip:${prefs.serverPort}$motionLabel"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps LauncherWallPanel HTTP API and motion detection running"
            setShowBadge(false)
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(clearMotionRunnable)
        mainHandler.removeCallbacks(autoDimRunnable)
        mainHandler.removeCallbacks(autoOffRunnable)
        motionDetector.stop()
        nsdAdvertiser.unregister()
        httpServer.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "wallpanel_service_channel"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_RESTART_SERVER = "com.diegodpd.launcherwallpanel.RESTART_SERVER"
        const val ACTION_REFRESH_CONFIG = "com.diegodpd.launcherwallpanel.REFRESH_CONFIG"

        fun start(context: Context, action: String? = null) {
            val intent = Intent(context.applicationContext, WallPanelService::class.java).apply {
                if (action != null) this.action = action
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }
    }
}
