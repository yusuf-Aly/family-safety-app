package com.nextgen.familysafety

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

class ParentActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = Ui.screen(this)
        Ui.title(root, "Parent Dashboard")

        if (Prefs.hasPin(this)) {
            val pin = Ui.input(root, "Enter Parent PIN", numeric = true)
            Ui.body(root, "Enter PIN, then tap Unlock to change rules.")
            Ui.button(root, "Unlock") {
                if (Prefs.checkPin(this, pin.text.toString().trim())) {
                    Prefs.putBoolean(this, "parent_unlocked_session", true)
                    recreate()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                }
            }
            if (!Prefs.getBoolean(this, "parent_unlocked_session")) {
                Ui.body(root, "Rules are locked until PIN is entered on this screen.")
                return
            }
        } else {
            Ui.body(root, "No Parent PIN set yet. Set it on the home screen first.")
        }

        Ui.body(root, "Rules (saved on this phone in v1; Firebase sync is a v2 TODO):")
        Ui.check(root, "Night lock (23:00-06:00)", Prefs.nightLock(this)) {
            Prefs.putBoolean(this, "night_lock", it)
        }
        Ui.check(root, "Reels-only at night (DM/story/call still blocked)", Prefs.reelsOnlyNight(this)) {
            Prefs.putBoolean(this, "reels_only_night", it)
        }
        Ui.check(root, "Instagram DM lock", Prefs.dmLock(this)) {
            Prefs.putBoolean(this, "dm_lock", it)
        }
        Ui.check(root, "Instagram Story lock", Prefs.storyLock(this)) {
            Prefs.putBoolean(this, "story_lock", it)
        }
        Ui.check(root, "Instagram Call lock", Prefs.callLock(this)) {
            Prefs.putBoolean(this, "call_lock", it)
        }

        val limit = Ui.input(root, "Daily social limit minutes (now ${Prefs.dailyLimitMinutes(this)})", numeric = true)
        Ui.button(root, "Save Daily Limit") {
            val v = limit.text.toString().toIntOrNull()
            if (v != null && v in 0..1440) {
                Prefs.putInt(this, "daily_limit_min", v)
                Toast.makeText(this, "Saved: $v minutes", Toast.LENGTH_SHORT).show()
            }
        }

        Ui.body(root, "Social minutes today: ${Rules.socialMinutesToday(this)}")
        Ui.body(root, "Last location: ${Prefs.lastLocationText(this)}")
        Ui.body(root, "--- Activity / blocked attempts ---\n${Prefs.logText(this)}")
        Ui.body(root, "--- Website domains (names only) ---\n${Prefs.domainLogText(this)}")
        Ui.body(root, "--- Queued alerts (Firebase sync TODO) ---\n${SyncStub.queuedAlerts(this)}")
    }

    override fun onDestroy() {
        if (isFinishing) Prefs.putBoolean(this, "parent_unlocked_session", false)
        super.onDestroy()
    }
}
