package com.diegodpd.launcherwallpanel.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.diegodpd.launcherwallpanel.R
import com.diegodpd.launcherwallpanel.control.DeviceController
import com.diegodpd.launcherwallpanel.control.WallPanelBus
import com.diegodpd.launcherwallpanel.control.WallPanelCommand
import com.diegodpd.launcherwallpanel.control.WallPanelState
import com.diegodpd.launcherwallpanel.data.WallPanelPrefs
import com.diegodpd.launcherwallpanel.service.WallPanelService

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: WallPanelPrefs
    private lateinit var controller: DeviceController
    private lateinit var webView: WebView
    private lateinit var statusOverlay: LinearLayout
    private lateinit var tvOverlayTitle: TextView
    private lateinit var tvOverlayMessage: TextView
    private lateinit var btnRetry: Button
    private lateinit var btnOpenSettings: Button
    private lateinit var blackOverlay: View
    private lateinit var cameraPrivacyDot: View
    private lateinit var settingsHotspot: View

    private val handler = Handler(Looper.getMainLooper())
    private var retryScheduled = false
    private var hotspotTapCount = 0
    private var lastHotspotTapMs = 0L
    private var lastLoadedUrl = ""

    private val autoRetryRunnable = Runnable {
        retryScheduled = false
        val url = prefs.dashboardUrl
        if (url.isNotBlank()) {
            loadDashboardUrl(url)
        }
    }

    private val commandListener: (WallPanelCommand) -> Unit = { cmd ->
        when (cmd) {
            is WallPanelCommand.LoadUrl -> loadDashboardUrl(cmd.url)
            is WallPanelCommand.Reload -> reloadCurrentPage()
            is WallPanelCommand.SetBrightness -> applyWindowBrightness(cmd.percent)
            is WallPanelCommand.SetBlackOverlay -> applyBlackOverlay(cmd.enabled)
            is WallPanelCommand.WakeScreen -> wakeUpWindow()
            is WallPanelCommand.SetKeepScreenOn -> applyKeepScreenOn(cmd.enabled)
            is WallPanelCommand.SetCameraIndicator -> applyCameraIndicator(cmd.active)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenBehavior()
        setContentView(R.layout.activity_main)

        prefs = WallPanelPrefs(this)
        controller = DeviceController(this)

        webView = findViewById(R.id.webView)
        statusOverlay = findViewById(R.id.statusOverlay)
        tvOverlayTitle = findViewById(R.id.tvOverlayTitle)
        tvOverlayMessage = findViewById(R.id.tvOverlayMessage)
        btnRetry = findViewById(R.id.btnRetry)
        btnOpenSettings = findViewById(R.id.btnOpenSettings)
        blackOverlay = findViewById(R.id.blackOverlay)
        cameraPrivacyDot = findViewById(R.id.cameraPrivacyDot)
        settingsHotspot = findViewById(R.id.settingsHotspot)

        setupWebView()
        setupInteractions()

        WallPanelBus.register(commandListener)
        WallPanelService.start(this)

        applyKeepScreenOn(prefs.keepScreenOn)
        applyCameraIndicator(WallPanelState.cameraActive)
        if (prefs.savedBrightnessPercent in 0..100) {
            applyWindowBrightness(prefs.savedBrightnessPercent)
        }

        val url = prefs.dashboardUrl
        if (url.isBlank()) {
            showFirstRunOverlay()
        } else {
            loadDashboardUrl(url)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_WAKE_UP, false)) {
            wakeUpWindow()
            applyBlackOverlay(false)
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
        applyKeepScreenOn(prefs.keepScreenOn)
        applyCameraIndicator(WallPanelState.cameraActive)

        val configuredUrl = prefs.dashboardUrl
        if (configuredUrl.isBlank()) {
            showFirstRunOverlay()
        } else if (configuredUrl != lastLoadedUrl) {
            loadDashboardUrl(configuredUrl)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveMode()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoRetryRunnable)
        WallPanelBus.unregister(commandListener)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenBehavior() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            builtInZoomControls = false
            displayZoomControls = false
        }

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank()) {
                    WallPanelState.currentUrl = url
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString() ?: "Error de red"
                    showErrorOverlay("No se pudo cargar Home Assistant\n($desc)\n\nReintentando en 10 s...")
                    scheduleAutoRetry()
                }
            }
        }
    }

    private fun setupInteractions() {
        btnRetry.setOnClickListener {
            handler.removeCallbacks(autoRetryRunnable)
            retryScheduled = false
            val url = prefs.dashboardUrl
            if (url.isNotBlank()) {
                loadDashboardUrl(url)
            }
        }

        btnOpenSettings.setOnClickListener {
            openSettings()
        }

        blackOverlay.setOnClickListener {
            applyBlackOverlay(false)
        }

        settingsHotspot.setOnClickListener {
            val now = System.currentTimeMillis()
            if (now - lastHotspotTapMs > 2_500L) {
                hotspotTapCount = 0
            }
            lastHotspotTapMs = now
            hotspotTapCount++
            if (hotspotTapCount >= 5) {
                hotspotTapCount = 0
                openSettings()
            }
        }
    }

    private fun loadDashboardUrl(url: String) {
        handler.removeCallbacks(autoRetryRunnable)
        retryScheduled = false
        lastLoadedUrl = url
        WallPanelState.currentUrl = url
        statusOverlay.visibility = View.GONE
        webView.loadUrl(url)
    }

    private fun reloadCurrentPage() {
        val url = prefs.dashboardUrl
        if (url.isBlank()) {
            showFirstRunOverlay()
            return
        }
        statusOverlay.visibility = View.GONE
        if (webView.url.isNullOrBlank()) {
            loadDashboardUrl(url)
        } else {
            webView.reload()
        }
    }

    private fun showFirstRunOverlay() {
        val ip = controller.getLocalIpAddress()
        tvOverlayTitle.text = getString(R.string.app_name)
        tvOverlayMessage.text =
            "Listo para vincular con Home Assistant.\n\n" +
                "1. Concede los permisos en Configurar.\n" +
                "2. Agrégala desde Home Assistant (autodescubrimiento mDNS).\n" +
                "3. Asigna su Dashboard URL desde Home Assistant.\n\n" +
                "http://$ip:${prefs.serverPort}/status"
        btnRetry.visibility = View.GONE
        statusOverlay.visibility = View.VISIBLE
    }

    private fun showErrorOverlay(message: String) {
        tvOverlayTitle.text = "Esperando conexión..."
        tvOverlayMessage.text = message
        btnRetry.visibility = View.VISIBLE
        statusOverlay.visibility = View.VISIBLE
    }

    private fun scheduleAutoRetry() {
        if (retryScheduled) return
        retryScheduled = true
        handler.postDelayed(autoRetryRunnable, 10_000L)
    }

    private fun applyKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun applyCameraIndicator(active: Boolean) {
        cameraPrivacyDot.visibility = if (active) View.VISIBLE else View.GONE
    }

    private fun applyWindowBrightness(percent: Int) {
        val params = window.attributes
        params.screenBrightness = (percent.coerceIn(1, 100) / 100f)
        window.attributes = params
    }

    private fun applyBlackOverlay(enabled: Boolean) {
        WallPanelState.blackOverlayActive = enabled
        blackOverlay.visibility = if (enabled) View.VISIBLE else View.GONE
        val params = window.attributes
        params.screenBrightness = if (enabled) {
            0.01f
        } else if (prefs.savedBrightnessPercent in 0..100) {
            prefs.savedBrightnessPercent.coerceIn(1, 100) / 100f
        } else {
            WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        window.attributes = params
    }

    private fun wakeUpWindow() {
        configureLockScreenBehavior()
        enableImmersiveMode()
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    @Suppress("DEPRECATION")
    private fun enableImmersiveMode() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
            )
    }

    companion object {
        const val EXTRA_WAKE_UP = "extra_wake_up"
    }
}
