package com.diegodpd.launcherwallpanel.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.diegodpd.launcherwallpanel.data.WallPanelPrefs
import com.diegodpd.launcherwallpanel.service.WallPanelService
import com.diegodpd.launcherwallpanel.ui.MainActivity

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = WallPanelPrefs(context)
        if (!prefs.startOnBoot) return

        WallPanelService.start(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        context.startActivity(launchIntent)
    }
}
