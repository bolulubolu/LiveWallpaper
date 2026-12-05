package com.example.livewallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private lateinit var ui: Ui
    private var step = 0
    private var styleTab = 0
    private var editKey = "home"
    private var scroll: ScrollView? = null
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val HOURS = intArrayOf(0, 1, 6, 24)
    private val LIMITS = intArrayOf(15, 20, 30)
    private val AMOUNTS = intArrayOf(20, 50, 90)

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) savePhoto(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        styleTab = prefs.profile("home").bg.coerceAtLeast(0) / Backgrounds.PER_STYLE
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (prefs.simple && step > 0) go(step - 1)
                else { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
            }
        })
        render()
    }

    private fun cur() = prefs.profile(prefs.key(editKey))
    private fun upd(f: (Profile) -> Profile) = prefs.update(prefs.key(editKey), f)
    private fun go(s: Int) { step = s; scroll = null; render() }

    // ---------------------------------------------------------------------------------------------
    private fun render() {
        val savedY = scroll?.scrollY ?: 0
        ui = Ui(this, Prefs.ACCENTS[prefs.accent])
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(ui.bg) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(28))
        }
        val sv = ScrollView(this).apply { addView(content) }
        root.addView(topBar())
        root.addView(sv, LinearLayout.LayoutParams(MATCH, 0, 1f))
        if (prefs.simple) { buildSimple(content); root.addView(footer()) } else buildAdvanced(content)
        setContentView(root)
        scroll = sv
        sv.post { sv.scrollTo(0, savedY) }
    }

    private fun topBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ui.dp(20), ui.dp(12), ui.dp(12), ui.dp(4))
        }
        bar.addView(ui.label(getString(R.string.app_name), 22f, true), LinearLayout.LayoutParams(0, WRAP, 1f))
        val t = if (prefs.simple) R.string.advanced_mode else R.string.simple_mode
        bar.addView(ui.button(getString(t), false, 16f, 48) { prefs.simple = !prefs.simple; step = 0; scroll = null; render() })
        return bar
    }

    private fun footer(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(14))
            setBackgroundColor(Color.WHITE)
        }
        if (step > 0) bar.addView(ui.button(getString(R.string.back), false) { go(step - 1) },
            LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (step < 2) rightMargin = ui.dp(12) })
        if (step < 2) bar.addView(ui.button(getString(R.string.next), true) { go(step + 1) },
            LinearLayout.LayoutParams(0, WRAP, 1.4f))
        return bar
    }

    // ---- Simple mode: 3 steps -------------------------------------------------------------------
    private fun buildSimple(c: LinearLayout) {
        c.addView(ui.label(getString(R.string.step_fmt, step + 1, 3), 16f, false, ui.accent))
        val titles = intArrayOf(R.string.step1_title, R.string.step2_title, R.string.step3_title)
        c.addView(ui.label(getString(titles[step]), 28f, true), ui.lp(2))
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0 until 3) {
            val seg = View(this).apply { background = ui.round(if (i <= step) ui.accent else ui.line, 4) }
            bar.addView(seg, LinearLayout.LayoutParams(0, ui.dp(8), 1f).apply { if (i < 2) rightMargin = ui.dp(6) })
        }
        c.addView(bar, ui.lp(12))
        when (step) {
            0 -> { backgroundSection(c, false); photoButton(c) }
            1 -> animationSection(c, false)
            else -> finishSection(c)
        }
    }

    // ---- Advanced mode: everything on one page --------------------------------------------------
    private fun buildAdvanced(c: LinearLayout) {
        if (prefs.separate) {
            val tabs = ui.choices(listOf(getString(R.string.home), getString(R.string.lock)), if (editKey == "home") 0 else 1) {
                editKey = if (it == 0) "home" else "lock"; render()
            }
            c.addView(tabs, ui.lp(4))
        }
        val pc = ui.card()
        pc.addView(ui.label(getString(R.string.preview), 20f, true))
        addPreview(pc, 220, 390)
        c.addView(pc, ui.lp(12))

        val bc = ui.card()
        bc.addView(ui.label(getString(R.string.backgrounds_title), 20f, true))
        backgroundSection(bc, true)
        photoButton(bc)
        bc.addView(ui.slider(getString(R.string.hue_title), cur().hue, 0, 360) { v -> upd { it.copy(hue = v) }; render() }, ui.lp(16))
        c.addView(bc, ui.lp(12))

        val ac = ui.card()
        animationSection(ac, true)
        c.addView(ac, ui.lp(12))

        val pw = ui.card(); powerSection(pw); c.addView(pw, ui.lp(12))
        val sc = ui.card(); scheduleSection(sc); c.addView(sc, ui.lp(12))

        val st = ui.card()
        st.addView(ui.toggleRow(getString(R.string.separate_title), prefs.separate) { on ->
            prefs.separate = on
            if (on) prefs.update("lock") { prefs.profile("home") }
            editKey = "home"
            render()
        })
        st.addView(ui.label(getString(R.string.theme_title), 18f, true), ui.lp(16))
        val sw = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Prefs.ACCENTS.forEachIndexed { i, col ->
            sw.addView(ui.swatch(col, i == prefs.accent) { prefs.accent = i; render() },
                LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)).apply { rightMargin = ui.dp(10) })
        }
        st.addView(sw, ui.lp(8))
        c.addView(st, ui.lp(12))

        c.addView(ui.button(getString(R.string.set_wallpaper), true, 22f, 68) { setWallpaper() }, ui.lp(20))
    }

    // ---- Sections -------------------------------------------------------------------------------
    private fun addPreview(parent: LinearLayout, wDp: Int, hDp: Int) {
        val pv = PreviewView(this)
        pv.setProfile(cur(), prefs.powerMode == 1)
        parent.addView(pv, LinearLayout.LayoutParams(ui.dp(wDp), ui.dp(hDp)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = ui.dp(12)
        })
    }

    private fun backgroundSection(parent: LinearLayout, advanced: Boolean) {
        val names = resources.getStringArray(R.array.styles)
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        names.forEachIndexed { i, n ->
            chips.addView(ui.chip(n, i == styleTab) { styleTab = i; render() },
                LinearLayout.LayoutParams(WRAP, ui.dp(52)).apply { rightMargin = ui.dp(8) })
        }
        parent.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) }, ui.lp(12))

        val avail = resources.displayMetrics.widthPixels - ui.dp(40) - (if (advanced) ui.dp(32) else 0)
        val cellW = (avail - ui.dp(12)) / 2
        val cellH = cellW * 4 / 3
        val selected = cur().bg
        for (r in 0 until 5) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in 0 until 2) {
                val idx = styleTab * Backgrounds.PER_STYLE + r * 2 + k
                row.addView(bgCell(idx, cellW, cellH, idx == selected, advanced),
                    LinearLayout.LayoutParams(cellW, cellH).apply { if (k == 0) rightMargin = ui.dp(12) })
            }
            parent.addView(row, ui.lp(12))
        }
    }

    private fun bgCell(idx: Int, w: Int, h: Int, selected: Boolean, showFav: Boolean): View {
        val frame = FrameLayout(this).apply {
            setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4))
            background = if (selected) ui.round(ui.accent, 20) else ui.round(Color.TRANSPARENT, 20)
        }
        val img = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(Backgrounds.thumb(this@MainActivity, idx, w - ui.dp(8), h - ui.dp(8)))
        }
        ui.clip(img, 16)
        frame.addView(img, FrameLayout.LayoutParams(MATCH, MATCH))
        if (idx % 2 == 0) frame.addView(ui.badge("▶"), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START).apply {
            setMargins(ui.dp(10), ui.dp(10), 0, 0)
        })
        if (selected) frame.addView(ui.badge("✓", ui.accent), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, ui.dp(10), ui.dp(10))
        })
        if (showFav) {
            val heart = TextView(this).apply {
                text = if (prefs.isFav(idx)) "♥" else "♡"
                textSize = 28f
                setTextColor(Color.WHITE)
                setShadowLayer(6f, 0f, 0f, Color.BLACK)
                setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2))
                setOnClickListener { prefs.toggleFav(idx); render() }
            }
            frame.addView(heart, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply { setMargins(0, ui.dp(6), ui.dp(6), 0) })
        }
        frame.setOnClickListener {
            upd { it.copy(bg = idx, elements = if (prefs.autoMatch) Elements.recommended(idx) else it.elements) }
            render()
        }
        return frame
    }

    private fun photoButton(parent: LinearLayout) {
        parent.addView(ui.button("📷 " + getString(R.string.choose_photo), false) { pickImage.launch("image/*") }, ui.lp(16))
    }

    private fun animationSection(parent: LinearLayout, advanced: Boolean) {
        val p = cur()
        if (!advanced) addPreview(parent, 200, 356)
        if (advanced) {
            parent.addView(ui.label(getString(R.string.elements_title), 20f, true))
            parent.addView(ui.toggleRow(getString(R.string.auto_match), prefs.autoMatch) { prefs.autoMatch = it; render() }, ui.lp(12))
        }
        parent.addView(ui.button(getString(R.string.recommended), false) {
            upd { it.copy(elements = Elements.recommended(it.bg)) }; render()
        }, ui.lp(16))
        if (!advanced) parent.addView(ui.label(getString(R.string.elements_title), 20f, true), ui.lp(16))
        val names = resources.getStringArray(R.array.elements)
        for (row in 0 until 4) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in 0 until 2) {
                val i = row * 2 + k
                val on = Elements.has(p.elements, i)
                val b = ui.button((if (on) "✓ " else "") + names[i], on, 19f, 64) {
                    upd { it.copy(elements = it.elements xor Elements.bit(i)) }; render()
                }
                r.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (k == 0) rightMargin = ui.dp(10) })
            }
            parent.addView(r, ui.lp(10))
        }
        parent.addView(ui.label(getString(R.string.amount_title), 20f, true), ui.lp(16))
        if (advanced) {
            parent.addView(ui.slider(getString(R.string.amount_title), p.amount, 0, 100) { v -> upd { it.copy(amount = v) }; render() })
            parent.addView(ui.slider(getString(R.string.speed_title), p.speed, 10, 100) { v -> upd { it.copy(speed = v) }; render() }, ui.lp(8))
        } else {
            val sel = when { p.amount < 35 -> 0; p.amount < 70 -> 1; else -> 2 }
            parent.addView(ui.choices(resources.getStringArray(R.array.amounts).toList(), sel) { i ->
                upd { it.copy(amount = AMOUNTS[i]) }; render()
            }, ui.lp(8))
        }
    }

    private fun finishSection(parent: LinearLayout) {
        addPreview(parent, 200, 356)
        parent.addView(ui.button(getString(R.string.set_wallpaper), true, 24f, 72) { setWallpaper() }, ui.lp(20))
        parent.addView(ui.label(getString(R.string.set_hint), 16f), ui.lp(10))
        val c1 = ui.card(); powerSection(c1); parent.addView(c1, ui.lp(20))
        val c2 = ui.card(); scheduleSection(c2); parent.addView(c2, ui.lp(12))
    }

    private fun powerSection(c: LinearLayout) {
        c.addView(ui.label(getString(R.string.power_title), 20f, true))
        c.addView(ui.label(getString(R.string.power_hint), 15f), ui.lp(4))
        c.addView(ui.choices(resources.getStringArray(R.array.power_modes).toList(), prefs.powerMode) {
            prefs.powerMode = it; render()
        }, ui.lp(12))
        if (prefs.powerMode == 2) {
            c.addView(ui.label(getString(R.string.battery_title), 16f), ui.lp(12))
            val idx = LIMITS.indexOf(prefs.batteryLimit).coerceAtLeast(0)
            c.addView(ui.choices(LIMITS.map { "$it%" }, idx) { prefs.batteryLimit = LIMITS[it]; render() }, ui.lp(8))
        }
    }

    private fun scheduleSection(c: LinearLayout) {
        c.addView(ui.label(getString(R.string.schedule_title), 20f, true))
        val idx = HOURS.indexOf(prefs.scheduleHours).coerceAtLeast(0)
        c.addView(ui.choices(resources.getStringArray(R.array.schedules).toList(), idx) {
            prefs.scheduleHours = HOURS[it]; prefs.resetSchedule(); render()
        }, ui.lp(12))
        if (prefs.scheduleHours > 0 && !prefs.simple) {
            c.addView(ui.toggleRow(getString(R.string.fav_only), prefs.favOnly) { prefs.favOnly = it; render() }, ui.lp(12))
        }
    }

    // ---- Actions --------------------------------------------------------------------------------
    private fun savePhoto(uri: Uri) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > 2000 || opts.outHeight / sample > 2000) sample *= 2
        val bmp = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return
        FileOutputStream(File(filesDir, "bg.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        upd { it.copy(bg = -1, elements = Elements.recommended(-1)) }
        prefs.touchPhoto()
        Toast.makeText(this, R.string.photo_saved, Toast.LENGTH_SHORT).show()
        render()
    }

    private fun setWallpaper() {
        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(this, AnimatedWallpaperService::class.java)
        )
        try { startActivity(intent) } catch (e: Exception) {
            startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }
}
