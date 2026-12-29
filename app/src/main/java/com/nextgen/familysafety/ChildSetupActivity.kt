package com.nextgen.familysafety

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class ChildSetupActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = Ui.screen(this)
        Ui.title(root, "Child Phone Setup")
        Ui.body(
            root,
            "Parent: complete this checklist once, with the child present. " +
                "No factory reset needed. WhatsApp, browser and games keep working."
        )

        // Pairing (local placeholder until Firebase sync lands in v2)
        val code = Ui.input(root, "Pairing code from parent phone (6 digits)", numeric = true)
        Ui.button(root, if (Prefs.isPaired(this)) "Paired ✓ (re-pair)" else "Pair This Phone") {
            val v = code.text.toString().trim()
            if (v.length == 6) {
                Prefs.setPaired(this, v)
                Prefs.log(this, "PAIRED", "Child phone paired (local placeholder)")
                Toast.makeText(this, "Paired", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Enter the 6-digit code", Toast.LENGTH_SHORT).show()
            }
        }

        Ui.body(root, "Permission checklist — tap each and allow:")
        Ui.button(root, "1. Accessibility (Family Safety Guard)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        Ui.button(root, "2. Usage Access") {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        Ui.button(root, "3. Display Over Other Apps") {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
        Ui.button(root, "4. Device Admin (uninstall protection)") {
            val admin = ComponentName(this, DeviceAdminReceiver::class.java)
            startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Prevents uninstall without parent PIN."
                )
            })
        }
        Ui.button(root, "5. Notifications + Location") {
            val perms = mutableListOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 100)
        }
        Ui.button(root, "6. Battery: Allow Background Running") {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        Ui.button(root, "7. Start Website Filter (VPN)") { startVpn() }
        Ui.button(root, "8. Start Location Service") {
            ContextCompat.startForegroundService(this, Intent(this, LocationService::class.java))
            Toast.makeText(this, "Location service started", Toast.LENGTH_SHORT).show()
        }

        Ui.body(root, "Last location: ${Prefs.lastLocationText(this)}")
        Ui.button(root, "SOS — Share My Location") {
            Prefs.log(this, "SOS", "SOS pressed. Last location: ${Prefs.lastLocationText(this)}")
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    Intent.EXTRA_TEXT,
                    "SOS from Family Safety. My location: ${Prefs.lastLocationText(this@ChildSetupActivity)}"
                )
            }
            startActivity(Intent.createChooser(share, "Send SOS"))
        }
    }

    private fun startVpn() {
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            @Suppress("DEPRECATION")
            startActivityForResult(prepare, 200)
        } else {
            startService(Intent(this, DnsVpnService::class.java))
            Toast.makeText(this, "Website filter started", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 200 && resultCode == RESULT_OK) {
            startService(Intent(this, DnsVpnService::class.java))
        }
    }

    companion object {
        fun hasLocationPermission(ctx: Context): Boolean =
            ContextCompat.checkSelfPermission(
                ctx, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }
}
