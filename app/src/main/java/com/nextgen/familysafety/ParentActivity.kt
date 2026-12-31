package com.nextgen.familysafety

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class ParentActivity : Activity() {

    private lateinit var root: LinearLayout
    private var unlocked = false
    private var remoteListening = false
    private var remoteStatusText: String? = null
    private var remoteAlertsText: String = "No remote alerts yet."

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = Ui.screen(this)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onPause() {
        super.onPause()
        // Re-lock when leaving the dashboard; remote data is only shown unlocked.
        if (!isChangingConfigurations) {
            unlocked = false
            remoteListening = false
            Sync.stopParentListeners()
        }
    }

    private fun render() {
        root.removeAllViews()
        Ui.header(root, "Parent Dashboard",
            "Rules, limits and the safety report for your child's phone.")
        when {
            !Prefs.hasPin(this) -> renderCreatePin()
            !unlocked -> renderUnlock()
            else -> renderDashboard()
        }
    }

    private fun renderCreatePin() {
        val card = Ui.card(root)
        Ui.section(card, "🔐  Create Parent PIN")
        Ui.body(card, "First time here. Create a 4–6 digit PIN. Only you should know it — " +
            "it protects rules, settings and uninstall.", Ui.MUTED)
        val pin1 = Ui.input(card, "New PIN (4–6 digits)", numericPin = true)
        val pin2 = Ui.input(card, "Confirm PIN", numericPin = true)
        val error = Ui.body(card, "", Ui.RED, 14f)
        Ui.button(card, "Create PIN & Open Dashboard") {
            val a = pin1.text.toString().trim()
            val b = pin2.text.toString().trim()
            when {
                a.length !in 4..6 -> {
                    error.text = "⚠ PIN must be 4 to 6 digits."
                    Ui.toast(this, "PIN must be 4 to 6 digits")
                }
                a != b -> {
                    error.text = "⚠ Both PINs do not match. Try again."
                    Ui.toast(this, "PINs do not match")
                }
                else -> {
                    Prefs.setPin(this, a)
                    Prefs.grantParentUnlock(this, 10)
                    unlocked = true
                    Prefs.log(this, "PIN_CREATED", "Parent PIN created")
                    Ui.toast(this, "✅ Parent PIN created")
                    render()
                }
            }
        }
    }

    private fun renderUnlock() {
        val card = Ui.card(root)
        Ui.section(card, "🔒  Dashboard Locked")
        Ui.body(card, "Enter your Parent PIN to see rules and the report. " +
            "Nothing is shown before unlocking.", Ui.MUTED)
        val pin = Ui.input(card, "Enter Parent PIN", numericPin = true)
        val error = Ui.body(card, "", Ui.RED, 14f)
        Ui.button(card, "Unlock Dashboard") {
            if (Prefs.checkPin(this, pin.text.toString().trim())) {
                Prefs.grantParentUnlock(this, 10)
                unlocked = true
                Ui.toast(this, "✅ Welcome back")
                render()
            } else {
                pin.text.clear()
                error.text = "⚠ Wrong PIN. Please try again."
                Prefs.log(this, "PIN_WRONG", "Wrong parent PIN entered")
                Ui.toast(this, "❌ Wrong PIN")
            }
        }
    }

    private fun renderDashboard() {
        // ---- Status ----
        val done = PermissionStatus.doneCount(this)
        val total = PermissionStatus.totalCount()
        Ui.banner(root,
            if (done == total) "✓ Protection is fully on ($done/$total steps)"
            else "⚠ Protection incomplete — $done of $total steps done. Open Child Setup to finish.",
            done == total)

        renderRemotePairing()
        startRemoteListeners()

        // ---- Rules ----
        val rules = Ui.card(root)
        Ui.section(rules, "🛡  Safety Rules")
        Ui.body(rules, "Changes save immediately and push to the paired child phone.", Ui.MUTED, 13f)
        Ui.switchRow(rules, "🔴 Block social media NOW",
            "Instant lock: Instagram, Facebook, X and Snapchat will not open until you turn this off.",
            Prefs.blockNow(this)) {
            Prefs.putBoolean(this, "block_now", it)
            Sync.pushRules(this)
            Ui.toast(this, if (it) "🔴 Social media BLOCKED now" else "Social media unblocked")
            render()
        }
        Ui.switchRow(rules, "Night lock",
            "At night (${Prefs.fmtTime(Prefs.nightStartMin(this))} – ${Prefs.fmtTime(Prefs.nightEndMin(this))}) social apps lock fully — unless Reels-only below is ON, then Instagram opens but DM/story/call stay locked.",
            Prefs.nightLock(this)) {
            Prefs.putBoolean(this, "night_lock", it)
            Sync.pushRules(this)
            Ui.toast(this, if (it) "Night lock ON" else "Night lock OFF")
            render()
        }
        Ui.switchRow(rules, "Reels-only at night",
            "This does NOT block Reels. At night Instagram opens for Reels only; DM, story and calls stay blocked. To block Reels use the Reels lock below.",
            Prefs.reelsOnlyNight(this)) {
            Prefs.putBoolean(this, "reels_only_night", it)
            Sync.pushRules(this)
            Ui.toast(this, if (it) "Reels-only night mode ON" else "Reels-only night mode OFF")
        }
        Ui.switchRow(rules, "Instagram DM lock",
            "Blocks the message section whenever this is ON. Reels stay open.",
            Prefs.dmLock(this)) {
            Prefs.putBoolean(this, "dm_lock", it)
            Sync.pushRules(this)
            Ui.toast(this, if (it) "DM lock ON" else "DM lock OFF")
        }
        Ui.switchRow(rules, "🚫 Instagram Reels lock (any time)",
            "Blocks the Reels section whenever this is ON — day or night, jab parent chahe. Home feed stays open.",
            Prefs.reelsLock(this)) {
            Prefs.putBoolean(this, "reels_lock", it)
            Sync.pushRules(this)
            Ui.toast(this, if (it) "🚫 Reels BLOCKED" else "Reels allowed")
        }
        Ui.switchRow(rules, "Instagram Story lock",
            "Blocks story dekhna aur story lagana dono, jab ON ho.",
            Prefs.storyLock(this)) {
            Prefs.putBoolean(this, "story_lock", it)
            Sync.pushRules(this)
            Ui.toast(this, if (it) "Story lock ON" else "Story lock OFF")
        }
        Ui.switchRow(rules, "Instagram Call lock",
            "Blocks Instagram audio/video call screens.",
            Prefs.callLock(this)) {
            Prefs.putBoolean(this, "call_lock", it)
            Sync.pushRules(this)
            Ui.toast(this, if (it) "Call lock ON" else "Call lock OFF")
        }

        // Night times
        Ui.body(rules, "Night lock time", Ui.TEXT, 15f)
        val timeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val startBtn = Ui.button(timeRow, "Starts ${Prefs.fmtTime(Prefs.nightStartMin(this))}", 1) {
            pickTime(Prefs.nightStartMin(this)) { mins ->
                Prefs.setNightStartMin(this, mins)
                Sync.pushRules(this)
                Ui.toast(this, "Night lock starts at ${Prefs.fmtTime(mins)}")
                render()
            }
        }
        startBtn.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { rightMargin = Ui.dp(this@ParentActivity, 8) }
        val endBtn = Ui.button(timeRow, "Ends ${Prefs.fmtTime(Prefs.nightEndMin(this))}", 1) {
            pickTime(Prefs.nightEndMin(this)) { mins ->
                Prefs.setNightEndMin(this, mins)
                Sync.pushRules(this)
                Ui.toast(this, "Night lock ends at ${Prefs.fmtTime(mins)}")
                render()
            }
        }
        endBtn.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { leftMargin = Ui.dp(this@ParentActivity, 8) }
        rules.addView(timeRow)

        // Daily limit stepper + slider
        Ui.body(rules, "Daily social-media limit (0 = no limit / off)", Ui.TEXT, 15f)
        val limitLabel = TextView(this).apply {
            text = "${Prefs.dailyLimitMinutes(this@ParentActivity)} minutes / day"
            textSize = 22f; setTextColor(Ui.NAVY)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, Ui.dp(this@ParentActivity, 6), 0, Ui.dp(this@ParentActivity, 2))
        }
        rules.addView(limitLabel)
        val slider = SeekBar(this).apply {
            max = 16 // 0..240 in 15-min steps
            progress = (Prefs.dailyLimitMinutes(this@ParentActivity) / 15).coerceIn(0, 16)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    limitLabel.text = "${p * 15} minutes / day"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val v = (sb?.progress ?: 0) * 15
                    Prefs.putInt(this@ParentActivity, "daily_limit_min", v)
                    Sync.pushRules(this@ParentActivity)
                    Ui.toast(this@ParentActivity, "✅ Daily limit saved: $v minutes")
                }
            })
        }
        rules.addView(slider)
        val stepRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val minus = Ui.button(stepRow, "− 15 min", 1) {
            val v = (Prefs.dailyLimitMinutes(this) - 15).coerceAtLeast(0)
            Prefs.putInt(this, "daily_limit_min", v)
            Sync.pushRules(this)
            Ui.toast(this, "Daily limit: $v minutes")
            render()
        }
        minus.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { rightMargin = Ui.dp(this@ParentActivity, 8) }
        val plus = Ui.button(stepRow, "+ 15 min", 1) {
            val v = (Prefs.dailyLimitMinutes(this) + 15).coerceAtMost(1440)
            Prefs.putInt(this, "daily_limit_min", v)
            Sync.pushRules(this)
            Ui.toast(this, "Daily limit: $v minutes")
            render()
        }
        plus.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { leftMargin = Ui.dp(this@ParentActivity, 8) }
        rules.addView(stepRow)

        Ui.button(rules, "💾  Save All Rules") {
            Prefs.log(this, "RULES_SAVED",
                "Night ${Prefs.fmtTime(Prefs.nightStartMin(this))}-${Prefs.fmtTime(Prefs.nightEndMin(this))}, " +
                    "limit ${Prefs.dailyLimitMinutes(this)}m")
            Sync.pushRules(this) { ok ->
                Ui.toast(this, if (ok) "✅ Rules saved & pushed to child phone"
                    else "✅ Rules saved on this phone (push will retry when paired/online)")
            }
            render()
        }
        Ui.button(rules, "📤  Push Rules to Child Phone", 1) {
            if (Sync.familyId(this).isEmpty()) {
                Ui.toast(this, "⚠ Pair first: Remote Pairing card above → Create pairing code")
            } else {
                Ui.toast(this, "Pushing rules…")
                Sync.pushRules(this) { ok ->
                    Ui.toast(this, if (ok) "✅ Rules pushed to child phone"
                        else "⚠ Push failed — check internet, rules stay saved here")
                }
            }
        }

        // ---- Test ----
        val test = Ui.card(root)
        Ui.section(test, "🧪  Test Protection")
        Ui.body(test, "Check blocking with your own eyes. If lock time/limit is not active, " +
            "Instagram will open normally — that is expected.", Ui.MUTED, 14f)
        Ui.button(test, "Test Instagram Block", 1) { openInstagram() }
        Ui.button(test, "Test Website Filter (instagram.com)", 1) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com")))
                Ui.toast(this, "Opening browser — site should not load if filter is ON")
            } catch (e: Exception) {
                Ui.toast(this, "⚠ No browser found on this phone")
            }
        }

        // ---- Report ----
        val report = Ui.card(root)
        Ui.section(report, "📊  Today's Report")
        Ui.statRow(report, "Social minutes today",
            "${Rules.socialMinutesToday(this)} / ${Prefs.dailyLimitMinutes(this)} min")
        Ui.statRow(report, "Night lock active now",
            if (Prefs.nightLock(this) && Rules.isNight(this)) "Yes 🔒" else "No")
        Ui.statRow(report, "Last location", Prefs.lastLocationText(this))
        Ui.button(report, "↻ Refresh Report", 1) {
            Ui.toast(this, "Report refreshed")
            render()
        }

        val attempts = Ui.card(root)
        Ui.section(attempts, "🚫  Activity & Blocked Attempts")
        Ui.body(attempts, Prefs.logText(this), Ui.TEXT, 13f)

        val domains = Ui.card(root)
        Ui.section(domains, "🌐  Websites (names only)")
        Ui.body(domains, "Domain names only — page content and searches are never stored.",
            Ui.MUTED, 13f)
        Ui.body(domains, Prefs.domainLogText(this), Ui.TEXT, 13f)

        val alerts = Ui.card(root)
        Ui.section(alerts, "🔔  Child Phone Alerts (remote)")
        Ui.body(alerts, remoteAlertsText, Ui.TEXT, 13f)
        Ui.body(alerts, "Alerts from the child phone appear here live when paired. " +
            "Local alert history on this phone:", Ui.MUTED, 13f)
        Ui.body(alerts, Sync.queuedAlerts(this), Ui.TEXT, 13f)

        // ---- Change Parent PIN ----
        val pinCard = Ui.card(root)
        Ui.section(pinCard, "🔑  Change Parent PIN")
        Ui.body(pinCard, "Changes the PIN on THIS phone. If the child phone has its own PIN, change it there too from its Parent Dashboard.", Ui.MUTED, 13f)
        val curPin = Ui.input(pinCard, "Current PIN", numericPin = true)
        val newPin = Ui.input(pinCard, "New PIN (4–6 digits)", numericPin = true)
        val newPin2 = Ui.input(pinCard, "Confirm new PIN", numericPin = true)
        val pinError = Ui.body(pinCard, "", Ui.RED, 14f)
        Ui.button(pinCard, "Change PIN") {
            val cur = curPin.text.toString().trim()
            val a = newPin.text.toString().trim()
            val b = newPin2.text.toString().trim()
            when {
                !Prefs.checkPin(this, cur) -> {
                    pinError.text = "⚠ Current PIN is wrong."
                    Prefs.log(this, "PIN_WRONG", "Wrong current PIN in change-PIN")
                    Ui.toast(this, "❌ Current PIN wrong")
                }
                a.length !in 4..6 -> {
                    pinError.text = "⚠ New PIN must be 4 to 6 digits."
                    Ui.toast(this, "New PIN must be 4 to 6 digits")
                }
                a != b -> {
                    pinError.text = "⚠ New PINs do not match. Try again."
                    Ui.toast(this, "New PINs do not match")
                }
                a == cur -> {
                    pinError.text = "⚠ New PIN is the same as the current PIN."
                    Ui.toast(this, "New PIN is same as current")
                }
                else -> {
                    Prefs.setPin(this, a)
                    Prefs.grantParentUnlock(this, 10)
                    Prefs.log(this, "PIN_CHANGED", "Parent PIN changed")
                    Ui.toast(this, "✅ Parent PIN changed")
                    render()
                }
            }
        }

        // ---- Uninstall (parent only) ----
        val uninstallCard = Ui.card(root)
        Ui.section(uninstallCard, "🗑  Uninstall App (Parent Only)")
        Ui.body(uninstallCard, "Only from this PIN-unlocked dashboard. This removes Device Admin protection and opens Android's uninstall screen — Android will still ask you to confirm. " +
            "Warning: uninstalling the parent phone app loses the pairing link; the child phone keeps its last rules.", Ui.MUTED, 13f)
        Ui.button(uninstallCard, "Allow Uninstall & Open Uninstall Screen", 2) {
            Prefs.grantParentUnlock(this, 10)
            try {
                val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                val admin = ComponentName(this, DeviceAdminReceiver::class.java)
                if (dpm.isAdminActive(admin)) dpm.removeActiveAdmin(admin)
            } catch (e: Exception) { /* uninstall screen will still guide */ }
            Prefs.log(this, "UNINSTALL_ALLOWED", "Parent allowed uninstall from dashboard")
            Ui.toast(this, "Device Admin removed — confirm uninstall on the next screen")
            try {
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")))
                } catch (e2: Exception) {
                    Ui.toast(this, "⚠ Open Settings → Apps → Family Safety → Uninstall")
                }
            }
        }

        Ui.button(root, "🔒 Lock Dashboard", 1) {
            Prefs.clearParentUnlock(this)
            unlocked = false
            Ui.toast(this, "Dashboard locked")
            render()
        }
    }

    private fun renderRemotePairing() {
        val card = Ui.card(root)
        Ui.section(card, "🔗  Remote Pairing")
        if (Sync.familyId(this).isEmpty()) {
            Ui.body(card, "Pair the child's phone once. Then every rule change here " +
                "reaches the child phone live, and child alerts/location appear here.", Ui.MUTED)
            Ui.button(card, "Create Pairing Code") {
                Ui.toast(this, "Creating pairing code…")
                Sync.createPairing(this) { code, error ->
                    if (code != null) {
                        Ui.toast(this, "✅ Pairing code: $code — enter it on the child phone")
                    } else {
                        Ui.toast(this, "⚠ ${error ?: "Pairing failed"}")
                    }
                    if (unlocked) render()
                }
            }
        } else {
            Ui.body(card, "✓ Paired family is set up. Rules push live to every paired child phone.", Ui.GREEN)
            Ui.body(card, "👶 Dusra bacha / dusra phone add karna hai? Us phone par yahi app install karo → Child Setup → bache ka naam + neeche wala code daalo → permission checklist complete karo. Har bacha alag naam se neeche status me dikhega. Rules sab bacho par ek jaise lagenge.", Ui.MUTED, 13f)
            val code = Sync.lastPairingCode(this)
            if (code.isNotEmpty()) {
                Ui.body(card, "Pairing code for the child phone:", Ui.MUTED, 13f)
                val big = TextView(this).apply {
                    text = code
                    textSize = 40f
                    setTextColor(Ui.NAVY)
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    letterSpacing = 0.25f
                    setPadding(0, Ui.dp(this@ParentActivity, 4), 0, Ui.dp(this@ParentActivity, 4))
                }
                card.addView(big)
                Ui.body(card, "On the child phone: Child Setup → Pair This Phone → enter this code.",
                    Ui.MUTED, 13f)
            }
            Ui.button(card, "Generate New Pairing Code", 1) {
                Ui.toast(this, "Generating new code…")
                Sync.createPairing(this) { newCode, error ->
                    if (newCode != null) {
                        Ui.toast(this, "✅ New pairing code: $newCode")
                    } else {
                        Ui.toast(this, "⚠ ${error ?: "Could not generate code"}")
                    }
                    if (unlocked) render()
                }
            }
            Ui.section(card, "📱  Child Phones Status (sab bache)")
            Ui.body(card, remoteStatusText
                ?: "Waiting for the child phone to report… (pair it, then open the app there)",
                Ui.TEXT, 14f)
        }
    }

    private fun startRemoteListeners() {
        if (remoteListening || Sync.familyId(this).isEmpty()) return
        remoteListening = true
        Sync.listenChildStatus(this) { status ->
            if (status != remoteStatusText) {
                remoteStatusText = status
                if (unlocked) render()
            }
        }
        Sync.listenAlerts(this) { alerts ->
            val text = if (alerts.isEmpty()) "No remote alerts yet."
                else alerts.joinToString("\n") { it.displayLine() }
            if (text != remoteAlertsText) {
                remoteAlertsText = text
                if (unlocked) render()
            }
        }
    }

    private fun pickTime(currentMin: Int, onPick: (Int) -> Unit) {
        TimePickerDialog(this, { _, hour, minute -> onPick(hour * 60 + minute) },
            currentMin / 60, currentMin % 60, false).show()
    }

    private fun openInstagram() {
        if (!PermissionStatus.accessibilityOn(this)) {
            Ui.toast(this, "⚠ Accessibility Guard is OFF — Instagram cannot be blocked. Turn it ON first.")
            try { startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (e: Exception) {}
            return
        }
        Prefs.putBoolean(this, "block_now", true)
        Sync.pushRules(this)
        val launch = packageManager.getLaunchIntentForPackage(Rules.INSTAGRAM)
        if (launch != null) {
            Ui.toast(this, "🔴 Block NOW is ON — opening Instagram, lock screen must appear")
            startActivity(launch)
        } else {
            Ui.toast(this, "⚠ Instagram is not installed on this phone")
        }
    }
}
