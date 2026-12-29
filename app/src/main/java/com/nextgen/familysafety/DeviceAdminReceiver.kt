package com.nextgen.familysafety

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Device Admin: app cannot be uninstalled until parent deactivates this with PIN flow. */
class DeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        // Grace window: returning from the activation screen must not
        // immediately trip the Settings guard and loop to the lock screen.
        Prefs.grantParentUnlock(context, 3)
        Prefs.log(context, "DEVICE_ADMIN_ON", "Uninstall protection enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Prefs.log(context, "DEVICE_ADMIN_OFF", "Uninstall protection disabled")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Family Safety protects this phone. Parent PIN is required to remove it."
}
