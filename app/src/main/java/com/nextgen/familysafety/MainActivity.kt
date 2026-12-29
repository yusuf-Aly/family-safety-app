package com.nextgen.familysafety

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = Ui.screen(this)
        Ui.title(root, "Family Safety")
        Ui.body(
            root,
            "Transparent parental control for a minor child, installed by a parent/guardian.\n" +
                "This app is visible. It does not read or record chats or messages."
        )

        Ui.button(root, "I am the Parent") {
            Prefs.setMode(this, "parent")
            startActivity(Intent(this, ParentActivity::class.java))
        }
        Ui.button(root, "This is the Child's Phone") {
            Prefs.setMode(this, "child")
            startActivity(Intent(this, ChildSetupActivity::class.java))
        }

        val pin = Ui.input(root, "Set / enter Parent PIN (4-6 digits)", numeric = true)
        Ui.button(root, if (Prefs.hasPin(this)) "Verify Parent PIN" else "Set Parent PIN") {
            val value = pin.text.toString().trim()
            if (value.length < 4) {
                Toast.makeText(this, "PIN must be at least 4 digits", Toast.LENGTH_SHORT).show()
            } else if (!Prefs.hasPin(this)) {
                Prefs.setPin(this, value)
                Toast.makeText(this, "Parent PIN set", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    this,
                    if (Prefs.checkPin(this, value)) "PIN correct" else "Wrong PIN",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
