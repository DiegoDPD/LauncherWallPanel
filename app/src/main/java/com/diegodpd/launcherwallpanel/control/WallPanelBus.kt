package com.diegodpd.launcherwallpanel.control

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

sealed class WallPanelCommand {
    data class LoadUrl(val url: String) : WallPanelCommand()
    data object Reload : WallPanelCommand()
    data class SetBrightness(val percent: Int) : WallPanelCommand()
    data class SetBlackOverlay(val enabled: Boolean) : WallPanelCommand()
    data object WakeScreen : WallPanelCommand()
    data class SetKeepScreenOn(val enabled: Boolean) : WallPanelCommand()
    data class SetCameraIndicator(val active: Boolean) : WallPanelCommand()
}

object WallPanelState {
    @Volatile
    var currentUrl: String = ""

    @Volatile
    var blackOverlayActive: Boolean = false

    @Volatile
    var motionDetected: Boolean = false

    @Volatile
    var lastMotionTimestampMs: Long = 0L

    @Volatile
    var cameraActive: Boolean = false

    @Volatile
    var lastMotionScore: Double = 0.0

    @Volatile
    var isDimmed: Boolean = false
}

object WallPanelBus {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(WallPanelCommand) -> Unit>()

    fun register(listener: (WallPanelCommand) -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun unregister(listener: (WallPanelCommand) -> Unit) {
        listeners.remove(listener)
    }

    fun dispatch(command: WallPanelCommand) {
        mainHandler.post {
            for (listener in listeners) {
                listener(command)
            }
        }
    }
}
