package com.nextgen.familysafety

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class LockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reason = intent.getStringExtra("reason")
            ?: "This is locked by Family Safety rules."
        val root = Ui.screen(this)
        Ui.header(root, "🔒 Locked for now", reason)

        val card = Ui.card(root)
        Ui.body(card, "WhatsApp, calls, alarm and school apps still work. " +
            "This lock is set by your parent to keep you safe — " +
            "social media will open again at the allowed time.", Ui.MUTED)
        Ui.statRow(card, "Night lock",
            "${Prefs.fmtTime(Prefs.nightStartMin(this))} – ${Prefs.fmtTime(Prefs.nightEndMin(this))}")
        Ui.statRow(card, "Social minutes today",
            "${Rules.socialMinutesToday(this)} / ${Prefs.dailyLimitMinutes(this)} min")

        // Parent escape hatch: correct PIN opens a 10-minute window where
        // Settings/setup screens are reachable again. No PIN = stays locked.
        val parentCard = Ui.card(root)
        Ui.section(parentCard, "👨‍👩‍👧  Parent?")
        if (Prefs.hasPin(this)) {
            Ui.body(parentCard, "Enter your Parent PIN to open setup/settings " +
                "for 10 minutes.", Ui.MUTED, 14f)
            val pin = Ui.input(parentCard, "Enter Parent PIN", numericPin = true)
            val error = Ui.body(parentCard, "", Ui.RED, 14f)
            Ui.button(parentCard, "🔓  Parent Unlock (10 min)") {
                if (Prefs.checkPin(this, pin.text.toString().trim())) {
                    Prefs.grantParentUnlock(this, 10)
                    Prefs.log(this, "PARENT_UNLOCK", "Parent unlocked from lock screen")
                    Ui.toast(this, "✅ Unlocked for 10 minutes")
                    startActivity(Intent(this, ChildSetupActivity::class.java))
                    finish()
                } else {
                    pin.text.clear()
                    error.text = "⚠ Wrong PIN. Please try again."
                    Prefs.log(this, "PIN_WRONG", "Wrong parent PIN on lock screen")
                    Ui.toast(this, "❌ Wrong PIN")
                }
            }
        } else {
            Ui.body(parentCard, "No Parent PIN is set yet, so setup is still open.", Ui.MUTED, 14f)
            Ui.button(parentCard, "⚙  Open Setup") {
                Prefs.grantParentUnlock(this, 10)
                startActivity(Intent(this, ChildSetupActivity::class.java))
                finish()
            }
        }

        Ui.button(root, "🏠  Go Home") {
            startActivity(Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            finish()
        }
        val status = TextView(this).apply {
            gravity = Gravity.CENTER; textSize = 14f; setTextColor(Ui.GREEN)
            setPadding(0, Ui.dp(this@LockActivity, 10), 0, 0)
        }
        Ui.button(root, "🙏  Request Extra Time", 1) {
            Prefs.log(this, "EXTRA_TIME_REQUEST", "Child requested extra time")
            status.text = "✓ Request saved. Your parent will see it in the report."
            Ui.toast(this, "✅ Extra-time request sent to report")
        }
        root.addView(status)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Stay on lock screen; Home button still works.
        Ui.toast(this, "🔒 Locked by Family Safety — tap Go Home")
    }
}
