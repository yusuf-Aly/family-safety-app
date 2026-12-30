package com.nextgen.familysafety

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout

class MainActivity : Activity() {

    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = Ui.screen(this)
        Sync.startChildSync(this) // live remote rules if this is a paired child phone
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        root.removeAllViews()
        Ui.header(
            root, "Welcome",
            "Transparent parental control for a minor child, installed by a parent/guardian. " +
                "This app stays visible and never reads or records chats or messages."
        )

        // Protection status summary
        val done = PermissionStatus.doneCount(this)
        val total = PermissionStatus.totalCount()
        val status = Ui.card(root)
        Ui.section(status, "Protection status")
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        Ui.chip(
            chipRow,
            if (done == total) "✓ FULLY PROTECTED" else "⚠ $done OF $total STEPS DONE",
            if (done == total) Ui.ChipState.ON else Ui.ChipState.WARN
        )
        status.addView(chipRow)
        Ui.statRow(status, "This phone is set as",
            when (Prefs.mode(this)) { "parent" -> "Parent"; "child" -> "Child"; else -> "Not chosen yet" })
        Ui.statRow(status, "Parent PIN", if (Prefs.hasPin(this)) "Set ✓" else "Not set")
        Ui.statRow(status, "Paired", if (Prefs.isPaired(this)) "Yes ✓" else "No")
        Ui.statRow(status, "Night lock",
            if (Prefs.nightLock(this))
                "${Prefs.fmtTime(Prefs.nightStartMin(this))} – ${Prefs.fmtTime(Prefs.nightEndMin(this))}"
            else "Off")
        Ui.statRow(status, "Social minutes today",
            "${Rules.socialMinutesToday(this)} / ${Prefs.dailyLimitMinutes(this)} min")

        // Mode cards
        val parent = Ui.card(root)
        Ui.section(parent, "👨‍👩‍👧  I am the Parent")
        Ui.body(parent, "Set rules, night lock, daily limit and see the safety report. " +
            "Protected by your Parent PIN.", Ui.MUTED)
        Ui.button(parent, "Open Parent Dashboard") {
            Prefs.setMode(this, "parent")
            startActivity(Intent(this, ParentActivity::class.java))
        }

        val child = Ui.card(root)
        Ui.section(child, "📱  This is the Child's Phone")
        Ui.body(child, "One-time permission checklist, website filter, location and SOS. " +
            "WhatsApp, browser for school work and games keep working.", Ui.MUTED)
        Ui.button(child, "Open Child Setup", 1) {
            Prefs.setMode(this, "child")
            startActivity(Intent(this, ChildSetupActivity::class.java))
        }

        val note = Ui.card(root)
        Ui.body(note, "How it works: parent sets the PIN and rules once. The child phone then " +
            "blocks social apps at night / after the daily limit, filters social and adult " +
            "websites in every browser (including Incognito), and keeps a report of blocked " +
            "attempts, website names and last location. No chat content is ever read.",
            Ui.MUTED, 14f)
    }
}
