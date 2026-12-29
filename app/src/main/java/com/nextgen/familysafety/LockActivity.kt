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
