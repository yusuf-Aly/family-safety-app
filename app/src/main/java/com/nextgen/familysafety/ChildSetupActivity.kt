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
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class ChildSetupActivity : Activity() {

    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = Ui.screen(this)
        Sync.startChildSync(this)
    }

    override fun onResume() {
        super.onResume()
        render() // live permission status refresh
    }

    private fun render() {
        root.removeAllViews()
        Ui.header(root, "Child Phone Setup",
            "Parent: finish this checklist once, with your child present. " +
                "No factory reset. WhatsApp, school browser and games keep working.")

        val items = PermissionStatus.items(this)
        val done = items.count { it.ok }
        val left = items.size - done
        Ui.banner(root,
            if (left == 0) "✓ Protection complete — all ${items.size} steps are ON"
            else "⚠ Protection incomplete — $left step${if (left == 1) "" else "s"} left ($done/${items.size} done)",
            left == 0)

        // ---- Parent unlock for Settings screens ----
        val unlockCard = Ui.card(root)
        Ui.section(unlockCard, "🔐  Parent Unlock")
        when {
            Prefs.parentUnlockActive(this) -> Ui.body(unlockCard,
                "✓ Settings are unlocked for a few minutes. Finish the steps below now.",
                Ui.GREEN, 14f)
            Prefs.hasPin(this) -> {
                Ui.body(unlockCard, "Enter the Parent PIN before opening permission/" +
                    "admin screens, otherwise the guard will send you to the lock screen.",
                    Ui.MUTED, 14f)
                val pin = Ui.input(unlockCard, "Enter Parent PIN", numericPin = true)
                val error = Ui.body(unlockCard, "", Ui.RED, 14f)
                Ui.button(unlockCard, "🔓  Unlock Settings (10 min)") {
                    if (Prefs.checkPin(this, pin.text.toString().trim())) {
                        Prefs.grantParentUnlock(this, 10)
                        Prefs.log(this, "PARENT_UNLOCK", "Parent unlocked in Child Setup")
                        Ui.toast(this, "✅ Settings unlocked for 10 minutes")
                        render()
                    } else {
                        pin.text.clear()
                        error.text = "⚠ Wrong PIN. Please try again."
                        Prefs.log(this, "PIN_WRONG", "Wrong parent PIN in Child Setup")
                        Ui.toast(this, "❌ Wrong PIN")
                    }
                }
            }
            else -> Ui.body(unlockCard,
                "No Parent PIN yet — first-time setup is open. Create the PIN in " +
                    "the Parent Dashboard when setup is done.", Ui.MUTED, 14f)
        }

        // ---- Pairing ----
        val pair = Ui.card(root)
        Ui.section(pair, "🔗  Pair This Phone")
        if (Sync.familyId(this).isNotEmpty() && Sync.role(this) == "child") {
            Ui.body(pair, "✓ This phone is paired with the parent phone. " +
                "Remote rules and alerts are live. Enter a new code only to re-pair.", Ui.GREEN)
        } else {
            Ui.body(pair, "On the parent phone open Parent Dashboard → Remote Pairing → " +
                "Create pairing code. Enter that 6-digit code here. " +
                "Har bache ke phone par yahi app install karke alag naam + yahi code daalo — sab bache ek hi parent dashboard me dikhenge.", Ui.MUTED)
        }
        val nameInput = Ui.input(pair, "Child name (e.g. Aarav phone)")
        if (Prefs.childName(this) != "Child phone") nameInput.setText(Prefs.childName(this))
        val code = Ui.input(pair, "6-digit pairing code", numericPin = true)
        Ui.button(pair, if (Prefs.isPaired(this)) "Re-pair Phone" else "Pair This Phone") {
            val v = code.text.toString().trim()
            val childName = nameInput.text.toString().trim()
            if (childName.isNotEmpty()) Prefs.setChildName(this, childName)
            if (v.length == 6 && v.all { it.isDigit() }) {
                Ui.toast(this, "Checking pairing code…")
                Sync.pairChild(this, v) { success, message ->
                    Ui.toast(this, message)
                    if (success) {
                        Prefs.log(this, "PAIRED", "Child phone paired with parent (remote sync live)")
                        render()
                    }
                }
            } else {
                Ui.toast(this, "⚠ Enter the full 6-digit code from the parent phone")
            }
        }

        // ---- Checklist ----
        val list = Ui.card(root)
        Ui.section(list, "✅  Permission Checklist")
        Ui.body(list, "Green = ON. Red = action needed. Tap the button, allow it, " +
            "then come back — status updates automatically.", Ui.MUTED, 14f)
        items.forEachIndexed { index, item ->
            checklistRow(list, index + 1, item)
        }
        Ui.button(list, "↻ Refresh Status", 1) {
            Ui.toast(this, "Status refreshed: ${PermissionStatus.doneCount(this)}/${PermissionStatus.totalCount()} ON")
            render()
        }

        // ---- Services ----
        val services = Ui.card(root)
        Ui.section(services, "⚙  Protection Services")
        Ui.statRow(services, "Website filter (VPN)",
            if (DnsVpnService.isRunning) "ON ✓" else "OFF")
        Ui.statRow(services, "Location service",
            if (LocationService.isRunning) "ON ✓" else "OFF")
        Ui.statRow(services, "Last location", Prefs.lastLocationText(this))
        if (DnsVpnService.isRunning) {
            Ui.button(services, "Stop Website Filter", 1) {
                Prefs.setWebsiteFilterWanted(this, false)
                startService(Intent(this, DnsVpnService::class.java)
                    .setAction(DnsVpnService.ACTION_STOP))
                Ui.toast(this, "Website filter stopping…")
                root.postDelayed({ render() }, 600)
            }
        } else {
            Ui.button(services, "▶ Start Website Filter") { startVpn() }
        }
        if (LocationService.isRunning) {
            Ui.button(services, "Stop Location Service", 1) {
                startService(Intent(this, LocationService::class.java)
                    .setAction(LocationService.ACTION_STOP))
                Ui.toast(this, "Location service stopping…")
                root.postDelayed({ render() }, 600)
            }
        } else {
            Ui.button(services, "▶ Start Location Service") {
                if (!PermissionStatus.locationOn(this)) {
                    Ui.toast(this, "⚠ Allow Location permission first (step 5)")
                } else {
                    ContextCompat.startForegroundService(
                        this, Intent(this, LocationService::class.java))
                    Ui.toast(this, "✅ Location service started")
                    root.postDelayed({ render() }, 600)
                }
            }
        }

        // ---- Test ----
        val test = Ui.card(root)
        Ui.section(test, "🧪  Test Protection")
        Ui.button(test, "Test Instagram Block", 1) {
            if (!PermissionStatus.accessibilityOn(this)) {
                Ui.toast(this, "⚠ Accessibility Guard is OFF — turn ON step 1 first, then test")
                try { startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (e: Exception) {}
            } else {
                Prefs.putBoolean(this, "block_now", true)
                val launch = packageManager.getLaunchIntentForPackage(Rules.INSTAGRAM)
                if (launch != null) {
                    Ui.toast(this, "🔴 Block NOW is ON — opening Instagram, lock must appear")
                    startActivity(launch)
                } else Ui.toast(this, "⚠ Instagram is not installed on this phone")
            }
        }
        Ui.button(test, "Test Reels Lock (Instagram)", 1) {
            if (!PermissionStatus.accessibilityOn(this)) {
                Ui.toast(this, "⚠ Accessibility Guard is OFF — turn ON step 1 first, then test")
            } else if (!Prefs.reelsLock(this)) {
                Ui.toast(this, "⚠ Reels lock is OFF — Parent Dashboard se ON karo, phir test karo")
            } else {
                val launch = packageManager.getLaunchIntentForPackage(Rules.INSTAGRAM)
                if (launch != null) {
                    Ui.toast(this, "Instagram khul raha hai — Reels tab dabao, wapas aana chahiye")
                    startActivity(launch)
                } else Ui.toast(this, "⚠ Instagram is not installed on this phone")
            }
        }
        Ui.button(test, "Test Website Filter (instagram.com)", 1) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com")))
                Ui.toast(this, "Opening browser — site should not load if filter is ON")
            } catch (e: Exception) {
                Ui.toast(this, "⚠ No browser found on this phone")
            }
        }

        // ---- Payment Mode ----
        val pay = Ui.card(root)
        Ui.section(pay, "💳  Payment Mode (15 min)")
        Ui.body(pay, "Payment/banking apps kabhi accessibility guard ya VPN dekh kar ruk jate hain. " +
            "Parent PIN daal kar Payment Mode ON karo: guard aur website filter 15 minute pause ho jayenge, " +
            "payment app khul jayega. Filter 15 minute baad khud wapas ON ho jayega. " +
            "Payment ke baad guard wapas ON karna hoga: Settings → Accessibility → Family Safety Guard. " +
            "Tab tak Block NOW/night/limit phir bhi chalega, sirf DM/Reels/Story section lock pause rahega.", Ui.MUTED, 13f)
        if (Prefs.paymentModeActive(this)) {
            Ui.body(pay, "✓ Payment Mode ON hai. Payment kar lo, phir guard wapas ON kar do.", Ui.GREEN, 14f)
            Ui.button(pay, "Guard Wapas ON Karo (Settings)", 1) {
                try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (e: Exception) {}
            }
        } else {
            val payPin = Ui.input(pay, "Enter Parent PIN", numericPin = true)
            Ui.button(pay, "💳  Payment Mode ON Karo (15 min)") {
                if (Prefs.parentUnlockActive(this) ||
                    Prefs.checkPin(this, payPin.text.toString().trim())
                ) {
                    Prefs.grantPaymentMode(this, 15)
                    Prefs.grantParentUnlock(this, 15)
                    startService(Intent(this, DnsVpnService::class.java)
                        .setAction(DnsVpnService.ACTION_PAUSE))
                    val guardOff = FamilyAccessibilityService.disableForPaymentMode()
                    Prefs.log(this, "PAYMENT_MODE", "Payment Mode ON for 15 min (guard off: $guardOff)")
                    Ui.toast(this, "💳 Payment Mode ON — ab payment app kholo")
                    root.postDelayed({ render() }, 800)
                } else {
                    payPin.text.clear()
                    Prefs.log(this, "PIN_WRONG", "Wrong PIN in Payment Mode")
                    Ui.toast(this, "❌ Wrong Parent PIN")
                }
            }
        }

        // ---- SOS ----
        val sos = Ui.card(root)
        Ui.section(sos, "🆘  Emergency")
        Ui.body(sos, "In danger? Tap SOS and send your location to a parent or trusted person.",
            Ui.MUTED)
        Ui.button(sos, "🆘  SOS — Share My Location", 2) {
            Prefs.log(this, "SOS", "SOS pressed. Last location: ${Prefs.lastLocationText(this)}")
            Ui.toast(this, "🆘 SOS ready — choose who to send it to")
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT,
                    "SOS! I need help. My location: ${Prefs.lastLocationText(this@ChildSetupActivity)}")
            }
            startActivity(Intent.createChooser(share, "Send SOS"))
        }
    }

    private fun checklistRow(parent: LinearLayout, number: Int, item: PermissionStatus.Item) {
        val ctx = parent.context
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(ctx, 10), 0, Ui.dp(ctx, 10))
        }
        // status circle
        val badge = android.widget.TextView(ctx).apply {
            text = if (item.ok) "✓" else "!"
            textSize = 17f; gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(android.graphics.Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(if (item.ok) Ui.GREEN else Ui.RED)
            }
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 38), Ui.dp(ctx, 38))
                .apply { rightMargin = Ui.dp(ctx, 12) }
        }
        row.addView(badge)

        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(android.widget.TextView(ctx).apply {
            text = "$number. ${item.title}"
            textSize = 16f; setTextColor(Ui.TEXT)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        texts.addView(android.widget.TextView(ctx).apply {
            text = item.desc; textSize = 13f; setTextColor(Ui.MUTED)
            setLineSpacing(0f, 1.12f)
        })
        val chipRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        Ui.chip(chipRow, if (item.ok) "● ON" else "● ACTION NEEDED",
            if (item.ok) Ui.ChipState.ON else Ui.ChipState.OFF)
        texts.addView(chipRow)
        row.addView(texts)
        parent.addView(row)

        if (!item.ok) {
            Ui.button(parent, actionLabel(item.key), 1) { openFix(item.key) }
        }
        Ui.divider(parent)
    }

    private fun actionLabel(key: String): String = when (key) {
        "accessibility" -> "Open Accessibility Settings"
        "usage" -> "Open Usage Access Settings"
        "overlay" -> "Allow Display Over Apps"
        "admin" -> "Activate Device Admin"
        "location_perm" -> "Allow Location Permission"
        "notifications" -> "Allow Notifications"
        "battery" -> "Allow Background Running"
        "vpn" -> "▶ Start Website Filter"
        "location_service" -> "▶ Start Location Service"
        else -> "Fix Now"
    }

    private fun openFix(key: String) {
        // Settings screens are guarded: parent must unlock with PIN first,
        // otherwise the guard redirects to the lock screen in a loop.
        val settingsKeys = setOf("accessibility", "usage", "overlay", "admin", "battery")
        if (key in settingsKeys) {
            if (Prefs.hasPin(this) && !Prefs.parentUnlockActive(this)) {
                Ui.toast(this, "🔐 Pehle upar Parent PIN se Unlock karo, phir ye step khulega")
                Prefs.log(this, "SETUP_BLOCKED_NO_PIN", "Setup step $key opened without parent unlock")
                return
            }
            if (!Prefs.hasPin(this)) Prefs.grantParentUnlock(this, 10)
        }
        when (key) {
            "accessibility" -> {
                Ui.toast(this, "Find 'Family Safety Guard' and turn it ON")
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            "usage" -> {
                Ui.toast(this, "Find Family Safety and allow Usage Access")
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
            "overlay" -> startActivity(Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            "admin" -> {
                val admin = ComponentName(this, DeviceAdminReceiver::class.java)
                startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Prevents uninstall without the parent.")
                })
            }
            "location_perm" -> ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION), 100)
            "notifications" -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    ActivityCompat.requestPermissions(
                        this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
                } else {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                }
            }
            "battery" -> try {
                startActivity(Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            "vpn" -> startVpn()
            "location_service" -> {
                if (!PermissionStatus.locationOn(this)) {
                    Ui.toast(this, "⚠ Allow Location permission first")
                } else {
                    ContextCompat.startForegroundService(
                        this, Intent(this, LocationService::class.java))
                    Ui.toast(this, "✅ Location service started")
                    root.postDelayed({ render() }, 600)
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        Ui.toast(this, if (granted) "✅ Permission allowed"
            else "⚠ Permission not allowed — protection stays incomplete")
        render()
    }

    private fun startVpn() {
        Prefs.setWebsiteFilterWanted(this, true)
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            Ui.toast(this, "Tap OK to allow the website filter")
            @Suppress("DEPRECATION")
            startActivityForResult(prepare, 200)
        } else {
            startService(Intent(this, DnsVpnService::class.java))
            Ui.toast(this, "✅ Website filter started")
            root.postDelayed({ render() }, 800)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 200) {
            if (resultCode == RESULT_OK) {
                startService(Intent(this, DnsVpnService::class.java))
                Ui.toast(this, "✅ Website filter started")
            } else {
                Ui.toast(this, "⚠ Website filter not allowed — sites stay unfiltered")
                Prefs.log(this, "VPN_DENIED", "Parent/child declined VPN consent")
            }
            root.postDelayed({ render() }, 800)
        }
    }

    companion object {
        fun hasLocationPermission(ctx: Context): Boolean =
            ContextCompat.checkSelfPermission(
                ctx, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }
}
