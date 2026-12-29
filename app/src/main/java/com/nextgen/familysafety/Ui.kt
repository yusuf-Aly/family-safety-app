package com.nextgen.familysafety

import android.app.Activity
import android.graphics.Color
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Tiny programmatic-UI helpers (plain Views, no layout XML risk). */
object Ui {
    fun screen(activity: Activity): LinearLayout {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        val scroll = ScrollView(activity)
        scroll.addView(root)
        activity.setContentView(scroll)
        return root
    }

    fun title(parent: LinearLayout, text: String) {
        parent.addView(TextView(parent.context).apply {
            this.text = text; textSize = 26f; setTextColor(Color.rgb(11, 31, 58))
            setPadding(0, 0, 0, 16)
        })
    }

    fun body(parent: LinearLayout, text: String) {
        parent.addView(TextView(parent.context).apply {
            this.text = text; textSize = 16f; setPadding(0, 8, 0, 8)
        })
    }

    fun button(parent: LinearLayout, text: String, onClick: () -> Unit): Button {
        val b = Button(parent.context).apply {
            this.text = text
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10, 0, 10) }
            setOnClickListener { onClick() }
        }
        parent.addView(b)
        return b
    }

    fun input(parent: LinearLayout, hint: String, numeric: Boolean = false): EditText {
        val e = EditText(parent.context).apply {
            this.hint = hint
            if (numeric) inputType = android.text.InputType.TYPE_CLASS_NUMBER or
                android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        parent.addView(e)
        return e
    }

    fun check(parent: LinearLayout, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        parent.addView(CheckBox(parent.context).apply {
            this.text = text; isChecked = checked; textSize = 17f
            setOnCheckedChangeListener { _, v -> onChange(v) }
        })
    }
}
