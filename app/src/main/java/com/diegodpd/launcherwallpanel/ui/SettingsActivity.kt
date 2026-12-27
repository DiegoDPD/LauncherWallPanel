package com.diegodpd.launcherwallpanel.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.diegodpd.launcherwallpanel.R
import com.diegodpd.launcherwallpanel.admin.WallPanelDeviceAdminReceiver
import com.diegodpd.launcherwallpanel.control.DeviceController
import com.diegodpd.launcherwallpanel.control.WallPanelBus
import com.diegodpd.launcherwallpanel.control.WallPanelCommand
import com.diegodpd.launcherwallpanel.data.WallPanelPrefs
import com.diegodpd.launcherwallpanel.service.WallPanelService

class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: WallPanelPrefs
    private lateinit var controller: DeviceController

    private lateinit var tvEndpointInfo: TextView
    private lateinit var etDashboardUrl: EditText
    private lateinit var etServerPort: EditText
    private lateinit var etApiKey: EditText
    private lateinit var swKeepScreenOn: SwitchCompat
    private lateinit var swStartOnBoot: SwitchCompat
    private lateinit var swMotionEnabled: SwitchCompat
    private lateinit var swMotionWakeScreen: SwitchCompat
    private lateinit var tvSensitivityLabel: TextView
    private lateinit var sbSensitivity: SeekBar
    private lateinit var etMotionHoldSeconds: EditText
    private lateinit var btnPermDeviceAdmin: Button
    private lateinit var btnPermWriteSettings: Button
    private lateinit var btnPermCamera: Button
    private lateinit var btnSave: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        prefs = WallPanelPrefs(this)
        controller = DeviceController(this)

        tvEndpointInfo = findViewById(R.id.tvEndpointInfo)
        etDashboardUrl = findViewById(R.id.etDashboardUrl)
        etServerPort = findViewById(R.id.etServerPort)
        etApiKey = findViewById(R.id.etApiKey)
        swKeepScreenOn = findViewById(R.id.swKeepScreenOn)
        swStartOnBoot = findViewById(R.id.swStartOnBoot)
        swMotionEnabled = findViewById(R.id.swMotionEnabled)
        swMotionWakeScreen = findViewById(R.id.swMotionWakeScreen)
        tvSensitivityLabel = findViewById(R.id.tvSensitivityLabel)
        sbSensitivity = findViewById(R.id.sbSensitivity)
        etMotionHoldSeconds = findViewById(R.id.etMotionHoldSeconds)
        btnPermDeviceAdmin = findViewById(R.id.btnPermDeviceAdmin)
        btnPermWriteSettings = findViewById(R.id.btnPermWriteSettings)
        btnPermCamera = findViewById(R.id.btnPermCamera)
        btnSave = findViewById(R.id.btnSave)

        loadValues()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionButtons()
        refreshEndpointInfo()
    }

    private fun loadValues() {
        etDashboardUrl.setText(prefs.dashboardUrl)
        etServerPort.setText(prefs.serverPort.toString())
        etApiKey.setText(prefs.apiKey)
        swKeepScreenOn.isChecked = prefs.keepScreenOn
        swStartOnBoot.isChecked = prefs.startOnBoot
        swMotionEnabled.isChecked = prefs.motionEnabled
        swMotionWakeScreen.isChecked = prefs.motionWakeScreen

        val sens = prefs.motionSensitivity
        sbSensitivity.progress = (sens - 1).coerceIn(0, 99)
        tvSensitivityLabel.text = "Sensibilidad: $sens"
        etMotionHoldSeconds.setText(prefs.motionHoldSeconds.toString())
    }

    private fun setupListeners() {
        sbSensitivity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                tvSensitivityLabel.text = "Sensibilidad: ${progress + 1}"
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        btnPermDeviceAdmin.setOnClickListener {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(
                    DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                    WallPanelDeviceAdminReceiver.componentName(this@SettingsActivity)
                )
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    getString(R.string.device_admin_description)
                )
            }
            startActivity(intent)
        }

        btnPermWriteSettings.setOnClickListener {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }

        btnPermCamera.setOnClickListener {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                REQ_CAMERA
            )
        }

        btnSave.setOnClickListener {
            saveAndReturn()
        }
    }

    private fun refreshEndpointInfo() {
        val ip = controller.getLocalIpAddress()
        val port = etServerPort.text.toString().toIntOrNull() ?: prefs.serverPort
        tvEndpointInfo.text = "http://$ip:$port/status"
    }

    private fun refreshPermissionButtons() {
        val adminOk = controller.isDeviceAdminEnabled()
        btnPermDeviceAdmin.text = if (adminOk) {
            "Administrador de dispositivo: ACTIVO"
        } else {
            "Activar Administrador de dispositivo (apagado real)"
        }

        val writeOk = controller.canWriteSettings()
        btnPermWriteSettings.text = if (writeOk) {
            "Control de brillo del sistema: ACTIVO"
        } else {
            "Permitir control de brillo del sistema"
        }

        val camOk = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        btnPermCamera.text = if (camOk) {
            "Permiso de cámara frontal: ACTIVO"
        } else {
            "Conceder permiso de cámara frontal"
        }
    }

    private fun saveAndReturn() {
        val oldPort = prefs.serverPort
        val newUrl = etDashboardUrl.text.toString().trim()
        val newPort = etServerPort.text.toString().toIntOrNull()?.coerceIn(1024, 65535)
            ?: WallPanelPrefs.DEFAULT_PORT
        val newHold = etMotionHoldSeconds.text.toString().toIntOrNull()?.coerceIn(5, 300)
            ?: WallPanelPrefs.DEFAULT_MOTION_HOLD_SECONDS

        prefs.dashboardUrl = newUrl
        prefs.serverPort = newPort
        prefs.apiKey = etApiKey.text.toString().trim()
        prefs.keepScreenOn = swKeepScreenOn.isChecked
        prefs.startOnBoot = swStartOnBoot.isChecked
        prefs.motionEnabled = swMotionEnabled.isChecked
        prefs.motionWakeScreen = swMotionWakeScreen.isChecked
        prefs.motionSensitivity = sbSensitivity.progress + 1
        prefs.motionHoldSeconds = newHold

        WallPanelBus.dispatch(WallPanelCommand.SetKeepScreenOn(prefs.keepScreenOn))
        if (newUrl.isNotBlank()) {
            WallPanelBus.dispatch(WallPanelCommand.LoadUrl(newUrl))
        }

        val action = if (newPort != oldPort) {
            WallPanelService.ACTION_RESTART_SERVER
        } else {
            WallPanelService.ACTION_REFRESH_CONFIG
        }
        WallPanelService.start(this, action)

        if (prefs.motionEnabled &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(
                this,
                "Activa el permiso de cámara para usar la detección de presencia.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(this, "Configuración guardada", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA) {
            refreshPermissionButtons()
        }
    }

    companion object {
        private const val REQ_CAMERA = 101
    }
}
