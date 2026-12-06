package com.example.livewallpaper

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** Small UI kit: large text (>=18sp), large touch targets (>=52dp), high contrast. */
class Ui(val ctx: Context, val accent: Int) {
    private val d = ctx.resources.displayMetrics.density
    val bg = Color.parseColor("#F5F3FA")
    val ink = Color.parseColor("#1B1B1F")
    val line = Color.parseColor("#C9C4D4")
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun dp(v: Int) = (v * d).toInt()

    fun round(fill: Int, r: Int = 16, stroke: Int = 0, sw: Int = 0) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(r).toFloat()
        if (sw > 0) setStroke(dp(sw), stroke)
    }

    fun lp(top: Int = 0, w: Int = MATCH, h: Int = WRAP) = LinearLayout.LayoutParams(w, h).apply { topMargin = dp(top) }

    fun label(s: String, sp: Float = 18f, bold: Boolean = false, color: Int = ink) = TextView(ctx).apply {
        text = s
        textSize = sp
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    fun button(title: String, filled: Boolean = true, sp: Float = 20f, minH: Int = 60, onClick: () -> Unit) = TextView(ctx).apply {
        text = title
        textSize = sp
        gravity = Gravity.CENTER
        minHeight = dp(minH)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(16), dp(8), dp(16), dp(8))
        if (filled) { setTextColor(Color.WHITE); background = round(accent, 18) }
        else { setTextColor(accent); background = round(Color.WHITE, 18, accent, 2) }
        setOnClickListener { onClick() }
    }

    fun chip(title: String, selected: Boolean, onClick: () -> Unit) = TextView(ctx).apply {
        text = title
        textSize = 18f
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(18), 0, dp(18), 0)
        if (selected) { setTextColor(Color.WHITE); background = round(accent, 26) }
        else { setTextColor(ink); background = round(Color.WHITE, 26, line, 2) }
        setOnClickListener { onClick() }
    }

    fun card() = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = round(Color.WHITE, 20)
    }

    fun badge(s: String, fill: Int = 0x99000000.toInt()) = TextView(ctx).apply {
        text = s
        textSize = 14f
        setTextColor(Color.WHITE)
        setPadding(dp(8), dp(2), dp(8), dp(2))
        background = round(fill, 12)
    }

    fun choices(options: List<String>, selected: Int, onPick: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEachIndexed { i, o ->
            val b = TextView(ctx).apply {
                text = o
                textSize = 17f
                gravity = Gravity.CENTER
                minHeight = dp(56)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(6), dp(8), dp(6), dp(8))
                if (i == selected) { setTextColor(Color.WHITE); background = round(accent, 14) }
                else { setTextColor(ink); background = round(Color.WHITE, 14, line, 2) }
                setOnClickListener { onPick(i) }
            }
            row.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i < options.size - 1) rightMargin = dp(8) })
        }
        return row
    }

    fun toggleRow(title: String, on: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(label(title, 18f), LinearLayout.LayoutParams(0, WRAP, 1f))
        val pill = TextView(ctx).apply {
            text = ctx.getString(if (on) R.string.on else R.string.off)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(76)
            minHeight = dp(52)
            if (on) { setTextColor(Color.WHITE); background = round(accent, 26) }
            else { setTextColor(ink); background = round(Color.WHITE, 26, line, 2) }
            setOnClickListener { onChange(!on) }
        }
        row.addView(pill)
        return row
    }

    fun slider(title: String, value: Int, lo: Int, hi: Int, onDone: (Int) -> Unit): LinearLayout {
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        box.addView(label(title, 18f, true))
        val sb = SeekBar(ctx).apply {
            max = hi - lo
            progress = value - lo
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            minimumHeight = dp(48)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, v: Int, user: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { onDone((s?.progress ?: 0) + lo) }
            })
        }
        box.addView(sb, lp())
        return box
    }

    fun swatch(color: Int, selected: Boolean, onClick: () -> Unit) = TextView(ctx).apply {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        text = if (selected) "✓" else ""
        textSize = 22f
        setTextColor(if (lum > 0.7) Color.BLACK else Color.WHITE)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color); setStroke(dp(2), line) }
        setOnClickListener { onClick() }
    }

    private fun pill(title: String, on: Boolean, onClick: () -> Unit) = TextView(ctx).apply {
        text = title
        textSize = 17f
        gravity = Gravity.CENTER
        minHeight = dp(56)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(8), dp(8), dp(8), dp(8))
        if (on) { setTextColor(Color.WHITE); background = round(accent, 14) }
        else { setTextColor(ink); background = round(Color.WHITE, 14, line, 2) }
        setOnClickListener { onClick() }
    }

    /** Options laid out in rows of [perRow] so long labels never get cut off. */
    fun choicesGrid(options: List<String>, selected: Int, perRow: Int = 2, onPick: (Int) -> Unit): LinearLayout {
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        var i = 0
        while (i < options.size) {
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in 0 until perRow) {
                val idx = i + k
                if (idx < options.size) {
                    row.addView(pill(options[idx], idx == selected) { onPick(idx) },
                        LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (k < perRow - 1) rightMargin = dp(8) })
                } else row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            }
            col.addView(row, lp(if (i == 0) 0 else 8))
            i += perRow
        }
        return col
    }

    fun clip(v: View, r: Int) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(r).toFloat())
            }
        }
        v.clipToOutline = true
    }
}
