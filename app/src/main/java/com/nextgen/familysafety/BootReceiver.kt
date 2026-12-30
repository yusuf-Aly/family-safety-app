package com.nextgen.familysafety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED && Prefs.mode(context) == "child") {
            Prefs.log(context, "BOOT", "Phone restarted; Family Safety restarting")
            Sync.startChildSync(context) // re-attach remote rules listener after reboot
            ContextCompat.startForegroundService(
                context, Intent(context, LocationService::class.java)
            )
            // Restart website filter if VPN consent is still granted.
            try {
                if (android.net.VpnService.prepare(context) == null) {
                    context.startService(Intent(context, DnsVpnService::class.java))
                }
            } catch (e: Exception) { /* parent can restart from Child Setup */ }
        }
    }
}
