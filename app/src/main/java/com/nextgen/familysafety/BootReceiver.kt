package com.nextgen.familysafety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val isChild = Prefs.mode(context) == "child" || Sync.role(context) == "child"
        if ((action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED) && isChild
        ) {
            Prefs.log(context, "BOOT", "Phone restarted or app updated; Family Safety restarting")
            Sync.startChildSync(context) // re-attach remote rules listener
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, LocationService::class.java)
                )
            } catch (e: Exception) { /* parent can restart from Child Setup */ }
            // Restart website filter if the parent wants it on and VPN
            // consent is still granted (covers reboot AND app update).
            try {
                if (Prefs.websiteFilterWanted(context) &&
                    android.net.VpnService.prepare(context) == null
                ) {
                    context.startService(Intent(context, DnsVpnService::class.java))
                }
            } catch (e: Exception) { /* parent can restart from Child Setup */ }
        }
    }
}
