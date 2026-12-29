package com.nextgen.familysafety

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

/** Live checks for every protection step. Used by Home + Child Setup. */
object PermissionStatus {

    data class Item(val key: String, val title: String, val desc: String, val ok: Boolean)

    fun accessibilityOn(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val target = ComponentName(ctx, FamilyAccessibilityService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(target, ignoreCase = true) }
    }

    fun usageAccessOn(ctx: Context): Boolean = try {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName
        ) == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { false }

    fun overlayOn(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)

    fun deviceAdminOn(ctx: Context): Boolean {
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(ctx, DeviceAdminReceiver::class.java))
    }

    fun locationOn(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun notificationsOn(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.areNotificationsEnabled()
        }

    fun batteryExempt(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun vpnOn(): Boolean = DnsVpnService.isRunning
    fun locationServiceOn(): Boolean = LocationService.isRunning

    fun items(ctx: Context): List<Item> = listOf(
        Item("accessibility", "Accessibility Guard",
            "Blocks locked apps and Instagram DM/story/call screens.", accessibilityOn(ctx)),
        Item("usage", "Usage Access",
            "Counts daily social-media minutes for the limit.", usageAccessOn(ctx)),
        Item("overlay", "Display Over Other Apps",
            "Shows the lock screen over blocked apps.", overlayOn(ctx)),
        Item("admin", "Device Admin",
            "Stops uninstall without the parent.", deviceAdminOn(ctx)),
        Item("location_perm", "Location Permission",
            "Needed for live location, area alerts and SOS.", locationOn(ctx)),
        Item("notifications", "Notifications",
            "Safety alerts and service status.", notificationsOn(ctx)),
        Item("battery", "Battery: Background Running",
            "Stops Android from killing protection in background.", batteryExempt(ctx)),
        Item("vpn", "Website Filter (VPN)",
            "Blocks social/adult sites in every browser, including Incognito.", vpnOn()),
        Item("location_service", "Location Service",
            "Keeps last location updated for the parent report.", locationServiceOn())
    )

    fun doneCount(ctx: Context): Int = items(ctx).count { it.ok }
    fun totalCount(): Int = 9
    fun allDone(ctx: Context): Boolean = doneCount(ctx) == totalCount()
}
