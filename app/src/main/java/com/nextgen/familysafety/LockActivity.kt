package com.nextgen.familysafety

import android.app.Activity
import android.content.Intent
import android.os.Bundle

class LockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val reason = intent.getStringExtra("reason") ?: "This is locked by Family Safety rules."
        val root = Ui.screen(this)
        Ui.title(root, "Locked for now")
        Ui.body(root, reason)
        Ui.body(root, "WhatsApp, calls, alarm and school apps still work.")
        Ui.button(root, "Go Home") {
            startActivity(Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            })
            finish()
        }
        Ui.button(root, "Request Extra Time") {
            Prefs.log(this, "EXTRA_TIME_REQUEST", "Child requested extra time")
            Ui.body(root, "Request saved. Parent will see it in the report.")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Stay on lock screen; Home button still works.
    }
}
