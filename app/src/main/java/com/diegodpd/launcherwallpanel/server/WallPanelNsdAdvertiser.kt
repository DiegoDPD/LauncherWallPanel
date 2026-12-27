package com.diegodpd.launcherwallpanel.server

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import com.diegodpd.launcherwallpanel.BuildConfig

/**
 * Advertises LauncherWallPanel via mDNS / Zeroconf (_launcherwallpanel._tcp.)
 * so Home Assistant can auto-discover the tablet on the local network.
 */
class WallPanelNsdAdvertiser(context: Context) {
    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var registrationListener: NsdManager.RegistrationListener? = null

    fun register(deviceId: String, port: Int) {
        unregister()

        val safeModel = Build.MODEL.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "WallPanel" }
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "LauncherWallPanel-$safeModel-${deviceId.take(4)}"
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("device_id", deviceId)
            setAttribute("model", Build.MODEL)
            setAttribute("manufacturer", Build.MANUFACTURER)
            setAttribute("version", BuildConfig.VERSION_NAME)
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i(TAG, "mDNS registered: ${info.serviceName} ($SERVICE_TYPE) on port $port")
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "mDNS registration failed: code=$errorCode")
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) {
                Log.i(TAG, "mDNS unregistered: ${info.serviceName}")
            }

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "mDNS unregistration failed: code=$errorCode")
            }
        }

        try {
            registrationListener = listener
            nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.e(TAG, "Error registering mDNS service", e)
            registrationListener = null
        }
    }

    fun unregister() {
        val listener = registrationListener ?: return
        registrationListener = null
        try {
            nsdManager.unregisterService(listener)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "WallPanelNsd"
        const val SERVICE_TYPE = "_launcherwallpanel._tcp."
    }
}
