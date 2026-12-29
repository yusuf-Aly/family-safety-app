package com.nextgen.familysafety

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** V2 design system: plain Views, navy/teal theme, cards, chips, switches. */
object Ui {
    val NAVY = Color.rgb(11, 31, 58)
    val TEAL = Color.rgb(0, 168, 143)
    val BG = Color.rgb(238, 243, 248)
    val TEXT = Color.rgb(23, 37, 56)
    val MUTED = Color.rgb(96, 112, 132)
    val GREEN = Color.rgb(22, 163, 74)
    val GREEN_BG = Color.rgb(220, 252, 231)
    val RED = Color.rgb(220, 38, 38)
    val RED_BG = Color.rgb(254, 226, 226)
    val AMBER = Color.rgb(180, 83, 9)
    val AMBER_BG = Color.rgb(254, 243, 199)
    val LINE = Color.rgb(203, 213, 225)

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun rounded(fill: Int, radiusDp: Int, ctx: Context, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setColor(fill)
            if (stroke != null) setStroke(dp(ctx, 1), stroke)
        }

    fun screen(activity: Activity): LinearLayout {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 18), dp(activity, 18), dp(activity, 18), dp(activity, 28))
        }
        val scroll = ScrollView(activity).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(root)
        }
        activity.setContentView(scroll)
        activity.window.statusBarColor = NAVY
        return root
    }

    fun header(parent: LinearLayout, title: String, subtitle: String) {
        val ctx = parent.context
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(NAVY, 22, ctx)
            setPadding(dp(ctx, 22), dp(ctx, 22), dp(ctx, 22), dp(ctx, 22))
            elevation = dp(ctx, 4).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 16) }
        }
        box.addView(TextView(ctx).apply {
            text = "🛡  FAMILY SAFETY"
            textSize = 12f; setTextColor(Color.rgb(94, 234, 212))
            typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.12f
        })
        box.addView(TextView(ctx).apply {
            text = title; textSize = 28f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(ctx, 6), 0, dp(ctx, 4))
        })
        box.addView(TextView(ctx).apply {
            text = subtitle; textSize = 15f
            setTextColor(Color.rgb(191, 219, 254)); setLineSpacing(0f, 1.15f)
        })
        parent.addView(box)
    }

    fun card(parent: LinearLayout): LinearLayout {
        val ctx = parent.context
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.WHITE, 20, ctx, LINE)
            setPadding(dp(ctx, 18), dp(ctx, 16), dp(ctx, 18), dp(ctx, 16))
            elevation = dp(ctx, 3).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 14) }
        }
        parent.addView(c)
        return c
    }

    fun section(parent: LinearLayout, text: String) {
        val ctx = parent.context
        parent.addView(TextView(ctx).apply {
            this.text = text; textSize = 18f; setTextColor(NAVY)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(ctx, 8))
        })
    }

    fun body(parent: LinearLayout, text: String, color: Int = TEXT, size: Float = 15f): TextView {
        val ctx = parent.context
        val tv = TextView(ctx).apply {
            this.text = text; textSize = size; setTextColor(color)
            setLineSpacing(0f, 1.18f)
            setPadding(0, dp(ctx, 2), 0, dp(ctx, 6))
        }
        parent.addView(tv)
        return tv
    }

    fun banner(parent: LinearLayout, text: String, ok: Boolean): TextView {
        val ctx = parent.context
        val tv = TextView(ctx).apply {
            this.text = text; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (ok) GREEN else AMBER)
            background = rounded(if (ok) GREEN_BG else AMBER_BG, 16, ctx)
            setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(ctx, 14) }
        }
        parent.addView(tv)
        return tv
    }

    enum class ChipState { ON, OFF, WARN }

    fun chip(parent: ViewGroup, text: String, state: ChipState): TextView {
        val ctx = parent.context
        val tv = TextView(ctx).apply {
            gravity = Gravity.CENTER; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5))
        }
        setChip(tv, text, state)
        parent.addView(tv)
        return tv
    }

    fun setChip(tv: TextView, text: String, state: ChipState) {
        tv.text = text
        when (state) {
            ChipState.ON -> { tv.setTextColor(GREEN); tv.background = rounded(GREEN_BG, 999, tv.context) }
            ChipState.OFF -> { tv.setTextColor(RED); tv.background = rounded(RED_BG, 999, tv.context) }
            ChipState.WARN -> { tv.setTextColor(AMBER); tv.background = rounded(AMBER_BG, 999, tv.context) }
        }
    }

    fun button(parent: LinearLayout, text: String, style: Int = 0, onClick: () -> Unit): Button {
        val ctx = parent.context
        val b = Button(ctx).apply {
            this.text = text; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            minHeight = dp(ctx, 54)
            stateListAnimator = null
            when (style) {
                1 -> { setTextColor(NAVY); background = rounded(Color.WHITE, 16, ctx, TEAL) }
                2 -> { setTextColor(Color.WHITE); background = rounded(RED, 16, ctx) }
                else -> { setTextColor(Color.WHITE); background = rounded(TEAL, 16, ctx) }
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 8); bottomMargin = dp(ctx, 4) }
            setOnClickListener { onClick() }
        }
        parent.addView(b)
        return b
    }

    fun input(parent: LinearLayout, hint: String, numericPin: Boolean = false): EditText {
        val ctx = parent.context
        val e = EditText(ctx).apply {
            this.hint = hint; textSize = 17f; setTextColor(TEXT)
            setHintTextColor(MUTED)
            background = rounded(Color.rgb(248, 250, 252), 14, ctx, LINE)
            setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
            minHeight = dp(ctx, 56)
            if (numericPin) {
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                gravity = Gravity.CENTER; letterSpacing = 0.35f
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(ctx, 6); bottomMargin = dp(ctx, 6) }
        }
        parent.addView(e)
        return e
    }

    fun switchRow(
        parent: LinearLayout, title: String, desc: String,
        checked: Boolean, onChange: (Boolean) -> Unit
    ): Switch {
        val ctx = parent.context
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(ctx, 10), 0, dp(ctx, 10))
        }
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(ctx).apply {
            text = title; textSize = 16f; setTextColor(TEXT); typeface = Typeface.DEFAULT_BOLD
        })
        if (desc.isNotEmpty()) texts.addView(TextView(ctx).apply {
            text = desc; textSize = 13f; setTextColor(MUTED); setLineSpacing(0f, 1.12f)
        })
        row.addView(texts)
        val sw = Switch(ctx).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }
        row.addView(sw)
        parent.addView(row)
        divider(parent)
        return sw
    }

    fun divider(parent: LinearLayout) {
        val ctx = parent.context
        parent.addView(View(ctx).apply {
            setBackgroundColor(Color.rgb(226, 232, 240))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1)
            )
        })
    }

    fun statRow(parent: LinearLayout, label: String, value: String) {
        val ctx = parent.context
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(ctx, 7), 0, dp(ctx, 7))
        }
        row.addView(TextView(ctx).apply {
            text = label; textSize = 14f; setTextColor(MUTED)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(ctx).apply {
            text = value; textSize = 15f; setTextColor(NAVY); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
        })
        parent.addView(row)
    }

    fun toast(ctx: Context, msg: String) =
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
}
