package com.example.livewallpaper

import android.content.Context
import android.graphics.*
import android.util.LruCache
import java.io.File
import java.util.Random
import kotlin.math.*

/**
 * 100 backgrounds = 10 styles x 10 variants, drawn in code (original art, no licence issues, tiny APK).
 * To use real photos/illustrations instead, put JPGs in assets/bg/bg_000.jpg ... bg_099.jpg.
 */
object Backgrounds {
    const val PER_STYLE = 10
    const val TOTAL = 100

    private class Spec(val hues: FloatArray, val s: Float, val vTop: Float, val vBot: Float, val shift: Float)

    private val specs = arrayOf(
        Spec(floatArrayOf(280f, 295f, 310f, 325f, 340f, 350f, 5f, 260f, 245f, 330f), 0.75f, 0.98f, 0.45f, 25f),   // romantic hearts
        Spec(floatArrayOf(200f, 220f, 260f, 300f, 340f, 20f, 50f, 170f, 150f, 190f), 0.55f, 0.98f, 0.60f, 40f),   // dreamy bokeh
        Spec(floatArrayOf(120f, 100f, 140f, 160f, 90f, 180f, 200f, 80f, 20f, 335f), 0.50f, 0.95f, 0.75f, 15f),   // nature (last two: sunset, afterglow)
        Spec(floatArrayOf(335f, 110f, 200f, 55f, 190f, 30f, 20f, 8f, 205f, 225f), 0.50f, 0.97f, 0.75f, 20f),      // seasons
        Spec(floatArrayOf(190f, 330f, 50f, 280f, 150f, 10f, 230f, 100f, 310f, 30f), 0.35f, 1.00f, 0.88f, 30f),    // watercolour
        Spec(floatArrayOf(260f, 200f, 340f, 20f, 160f, 300f, 60f, 220f, 0f, 120f), 0.80f, 0.90f, 0.25f, 60f),     // abstract
        Spec(floatArrayOf(240f, 260f, 220f, 280f, 200f, 300f, 250f, 230f, 270f, 210f), 0.80f, 0.15f, 0.45f, -20f),// starry night
        Spec(floatArrayOf(200f, 190f, 210f, 180f, 220f, 170f, 230f, 195f, 205f, 215f), 0.70f, 0.95f, 0.85f, 10f), // ocean
        Spec(floatArrayOf(330f, 300f, 350f, 20f, 50f, 280f, 310f, 340f, 10f, 320f), 0.45f, 1.00f, 0.80f, 15f),    // flowers
        Spec(floatArrayOf(200f, 205f, 195f, 210f, 45f, 30f, 190f, 215f, 200f, 185f), 0.45f, 0.98f, 0.88f, 10f)    // storybook
    )

    private val thumbs = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun hsv(h: Float, s: Float, v: Float, a: Int = 255): Int =
        Color.HSVToColor(a, floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))

    /** [top, bottom, light accent] */
    fun palette(index: Int, hueShift: Int = 0): IntArray {
        val sp = specs[index / PER_STYLE]
        val h = sp.hues[index % PER_STYLE] + hueShift
        return intArrayOf(hsv(h, sp.s * 0.85f, sp.vTop), hsv(h + sp.shift, sp.s, sp.vBot), hsv(h + sp.shift * 0.5f, 0.25f, 1f))
    }

    fun heartPath(): Path = Path().apply {
        moveTo(0f, 0.45f)
        cubicTo(-0.65f, -0.05f, -0.45f, -0.55f, 0f, -0.2f)
        cubicTo(0.45f, -0.55f, 0.65f, -0.05f, 0f, 0.45f)
        close()
    }

    fun thumb(ctx: Context, index: Int, w: Int, h: Int): Bitmap {
        val key = "$index:$w:$h"
        return thumbs.get(key) ?: render(ctx, index, w, h, 0).also { thumbs.put(key, it) }
    }

    /** A background = fixed base picture + (for some styles) a separate layer of its elements that drifts slowly. */
    class Bg(val base: Bitmap, val layer: Bitmap?)

    private val layeredStyles = setOf(0, 1, 3, 4, 5, 8, 9)

    /** true if something on this background moves (shown as ▶ in the picker) */
    fun moves(index: Int): Boolean {
        if (index < 0) return false
        val st = index / PER_STYLE
        return st in layeredStyles || (index % 2 == 0 && (st == 6 || st == 7))
    }

    fun renderLayered(ctx: Context, index: Int, w: Int, h: Int, hue: Int): Bg {
        if (index < 0) return Bg(photo(ctx, w, h), null)
        val asset = fromAssets(ctx, index, w, h)
        if (asset != null) return Bg(applyHue(asset, hue), null)
        val (b, l) = procedural(ctx, index, w, h)
        return Bg(applyHue(b, hue), l?.let { applyHue(it, hue) })
    }

    /** Flat (single bitmap) version, used for thumbnails. */
    fun render(ctx: Context, index: Int, w: Int, h: Int, hue: Int): Bitmap {
        val bg = renderLayered(ctx, index, w, h, hue)
        val l = bg.layer ?: return bg.base
        Canvas(bg.base).drawBitmap(l, 0f, 0f, null)
        return bg.base
    }

    private fun applyHue(src: Bitmap, hue: Int): Bitmap {
        if (hue % 360 == 0) return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = Paint().apply { colorFilter = ColorMatrixColorFilter(hueMatrix(hue.toFloat())) }
        Canvas(out).drawBitmap(src, 0f, 0f, p)
        return out
    }

    private fun hueMatrix(deg: Float): ColorMatrix {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return ColorMatrix(floatArrayOf(
            0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
            0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
            0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
    }

    private fun cropTo(src: Bitmap, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val s = max(w / src.width.toFloat(), h / src.height.toFloat())
        val m = Matrix()
        m.postScale(s, s)
        m.postTranslate((w - src.width * s) / 2f, (h - src.height * s) / 2f)
        Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun fromAssets(ctx: Context, index: Int, w: Int, h: Int): Bitmap? = try {
        ctx.assets.open("bg/bg_%03d.jpg".format(index)).use { BitmapFactory.decodeStream(it) }?.let { cropTo(it, w, h) }
    } catch (e: Exception) { null }

    private fun photo(ctx: Context, w: Int, h: Int): Bitmap {
        val f = File(ctx.filesDir, "bg.jpg")
        val src = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        if (src == null) return render(ctx, 0, w, h, 0)
        val out = cropTo(src, w, h)
        Canvas(out).drawColor(Color.argb(45, 0, 0, 0))
        return out
    }

    private fun procedural(ctx: Context, index: Int, w: Int, h: Int): Pair<Bitmap, Bitmap?> {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val style = index / PER_STYLE
        val v = index % PER_STYLE
        val pal = palette(index)
        val layerBmp = if (style in layeredStyles) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) else null
        val lc = if (layerBmp != null) Canvas(layerBmp) else c
        val art = Art(ctx, c, lc, w.toFloat(), h.toFloat(), Random(index * 7919L + 13L), pal, v, specs[style].hues[v])
        art.p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), pal[0], pal[1], Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), art.p)
        art.p.shader = null
        when (style) {
            0 -> art.romance()
            1 -> art.dreamy()
            2 -> art.nature()
            3 -> art.seasons()
            4 -> art.watercolor()
            5 -> art.abstractArt()
            6 -> art.starry()
            7 -> art.ocean()
            8 -> art.flowers()
            else -> art.storybook()
        }
        return Pair(bmp, layerBmp)
    }

    private class Art(val ctx: Context, val baseCanvas: Canvas, val layerCanvas: Canvas, val W: Float, val H: Float, val r: Random, val pal: IntArray, val v: Int, val hue: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        val u = W / 1080f
        var c: Canvas = baseCanvas

        /** Everything drawn between useLayer() and useBase() goes on the slowly-moving element layer. */
        fun useLayer() { c = layerCanvas }
        fun useBase() { c = baseCanvas }

        fun f() = r.nextFloat()

        fun glow(x: Float, y: Float, rad: Float, color: Int, alpha: Int) {
            p.shader = RadialGradient(x, y, rad, (color and 0xFFFFFF) or (alpha shl 24), color and 0xFFFFFF, Shader.TileMode.CLAMP)
            c.drawCircle(x, y, rad, p)
            p.shader = null
        }

        /** Draw an open-source sprite centred at (cx, cy) with its longest side = size. */
        fun sprite(list: List<Bitmap>, i: Int, cx: Float, cy: Float, size: Float, rot: Float, alpha: Int) {
            val b = list[i % list.size]
            c.save(); c.translate(cx, cy); c.rotate(rot)
            val s = size / max(b.width, b.height)
            c.scale(s, s)
            p.alpha = alpha
            c.drawBitmap(b, -b.width / 2f, -b.height / 2f, p)
            c.restore()
        }

        /** Draw a tree sprite standing on (x, baseY), [height] tall. */
        fun treeSprite(list: List<Bitmap>, i: Int, x: Float, baseY: Float, height: Float) {
            val b = list[i % list.size]
            c.save(); c.translate(x, baseY)
            val s = height / b.height
            c.scale(s, s)
            p.alpha = 255
            c.drawBitmap(b, -b.width / 2f, -b.height.toFloat(), p)
            c.restore()
        }

        fun ridgeY(x: Float, base: Float, amp: Float, fr: Float, ph: Float): Float =
            base - amp * (sin(x / W * 6.283f * fr + ph) + 0.5f * sin(x / W * 6.283f * fr * 2.3f + ph * 1.7f))

        fun ridge(base: Float, amp: Float, fr: Float, ph: Float, color: Int) {
            val path = Path()
            path.moveTo(0f, H)
            val dx = W / 48f
            var x = 0f
            while (x <= W + dx) {
                path.lineTo(x, ridgeY(x, base, amp, fr, ph))
                x += dx
            }
            path.lineTo(W, H)
            path.close()
            p.color = color
            c.drawPath(path, p)
        }

        fun romance() {
            glow(W * 0.5f, H * 0.32f, W * 0.95f, Color.WHITE, 120)
            val hp = heartPath()
            useLayer()
            repeat(14) {
                val s = W * (0.08f + f() * 0.22f)
                c.save()
                c.translate(f() * W, f() * H)
                c.rotate(f() * 40f - 20f)
                c.scale(s, s)
                p.color = hsv(hue + f() * 30f - 10f, 0.35f, 1f)
                p.alpha = 28 + r.nextInt(50)
                c.drawPath(hp, p)
                c.restore()
            }
            if (v % 2 == 1) {
                val s = W * 0.85f
                c.save()
                c.translate(W * 0.5f, H * 0.42f)
                c.scale(s, s)
                p.shader = LinearGradient(0f, -0.5f, 0f, 0.5f, hsv(hue, 0.25f, 1f, 235), hsv(hue + 25f, 0.85f, 0.85f, 235), Shader.TileMode.CLAMP)
                c.drawPath(hp, p)
                p.shader = null
                p.color = Color.WHITE
                p.alpha = 90
                c.drawOval(RectF(-0.34f, -0.34f, -0.1f, -0.2f), p)
                c.restore()
            }
            useBase()
        }

        fun dreamy() {
            glow(W * 0.3f, H * 0.22f, W * 0.8f, Color.WHITE, 100)
            useLayer()
            repeat(28) {
                val rad = W * (0.03f + f() * 0.12f)
                val x = f() * W
                val y = f() * H
                p.style = Paint.Style.FILL
                p.color = hsv(hue + f() * 60f - 30f, 0.3f, 1f)
                p.alpha = 25 + r.nextInt(45)
                c.drawCircle(x, y, rad, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f * u + rad * 0.03f
                p.alpha = 70 + r.nextInt(70)
                c.drawCircle(x, y, rad, p)
            }
            p.style = Paint.Style.FILL
            useBase()
        }

        fun nature() {
            if (v >= 8) { dusk(); return }
            val sx = W * (0.2f + 0.6f * f())
            val sy = H * (0.14f + 0.12f * f())
            glow(sx, sy, W * 0.55f, hsv(50f, 0.25f, 1f), 200)
            p.color = Color.WHITE
            p.alpha = 235
            c.drawCircle(sx, sy, W * 0.05f, p)
            for (i in 0 until 4) {
                ridge(H * (0.46f + i * 0.13f), H * (0.075f - i * 0.01f), 1.1f + f() * 1.4f, f() * 6.28f,
                    hsv(hue + 40f - i * 14f, 0.32f + i * 0.1f, 0.88f - i * 0.17f))
            }
        }

        /** Nature variant 8 = sunset (日落), variant 9 = afterglow (晚霞). */
        fun dusk() {
            val sunset = v == 8
            val cols = if (sunset)
                intArrayOf(hsv(228f, .55f, .38f), hsv(290f, .45f, .62f), hsv(8f, .72f, .98f), hsv(40f, .65f, 1f))
            else
                intArrayOf(hsv(248f, .62f, .28f), hsv(290f, .50f, .52f), hsv(335f, .55f, .85f), hsv(18f, .68f, 1f))
            p.shader = LinearGradient(0f, 0f, 0f, H * 0.78f, cols, floatArrayOf(0f, 0.38f, 0.62f, 0.75f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, W, H, p)
            p.shader = null
            val hy = H * 0.66f
            if (sunset) {
                glow(W * 0.5f, hy, W * 0.95f, hsv(35f, .6f, 1f), 235)
                p.color = hsv(42f, .18f, 1f)
                c.drawCircle(W * 0.5f, hy - W * 0.02f, W * 0.09f, p)
            } else {
                glow(W * 0.5f, hy, W * 1.0f, hsv(15f, .7f, 1f), 200)
                glow(W * 0.2f, hy - H * 0.05f, W * 0.6f, hsv(330f, .5f, 1f), 120)
                repeat(7) {                       // long streaky afterglow clouds
                    val cy = H * (0.12f + 0.4f * f())
                    val cw = W * (0.4f + 0.5f * f())
                    val cx = f() * W
                    p.color = hsv(340f + f() * 50f, .45f, 1f)
                    p.alpha = 70 + r.nextInt(80)
                    c.drawOval(RectF(cx - cw / 2f, cy, cx + cw / 2f, cy + H * 0.012f + H * 0.012f * f()), p)
                }
            }
            for (i in 0 until 3) {
                ridge(H * (0.66f + i * 0.08f), H * (0.06f - i * 0.012f), 1.1f + f() * 1.2f, f() * 6f,
                    hsv(if (sunset) 285f else 250f, .5f, .36f - i * 0.11f))
            }
        }

        fun seasons() {
            val s = when (v) { 0, 1 -> 0; 2, 3, 4 -> 1; 5, 6, 7 -> 2; else -> 3 }
            glow(W * 0.75f, H * 0.15f, W * 0.5f, Color.WHITE, 170)
            val g1 = when (s) { 0 -> hsv(100f, .5f, .85f); 1 -> hsv(120f, .65f, .65f); 2 -> hsv(35f, .7f, .8f); else -> hsv(210f, .08f, .99f) }
            val g2 = when (s) { 0 -> hsv(110f, .55f, .68f); 1 -> hsv(125f, .7f, .48f); 2 -> hsv(22f, .75f, .58f); else -> hsv(215f, .15f, .9f) }
            val ph1 = f() * 6f
            val ph2 = f() * 6f
            ridge(H * 0.62f, H * 0.06f, 1.3f, ph1, g1)
            ridge(H * 0.78f, H * 0.05f, 1.8f, ph2, g2)

            // open-source sprites (assets/sprites); built-in shapes are used when a kind is missing
            val trees = Sprites.get(ctx, "tree")
            val petals = Sprites.get(ctx, "petal")
            val leaves = Sprites.get(ctx, "leaf")
            val flakes = Sprites.get(ctx, "snowflake")
            if (trees.isNotEmpty()) {
                for (i in 0 until 3) {
                    val x = W * (0.12f + 0.38f * i + 0.1f * f())
                    treeSprite(trees, i + v, x, ridgeY(x, H * 0.62f, H * 0.06f, 1.3f, ph1) + H * 0.01f, H * (0.16f + 0.06f * f()))
                }
            }
            useLayer()
            repeat(if (s == 3) 50 else 40) { idx ->
                val x = f() * W
                val y = if (s == 3) f() * H else H * (0.6f + 0.4f * f())
                when {
                    s == 0 && petals.isNotEmpty() -> sprite(petals, idx, x, y, W * (0.03f + 0.03f * f()), f() * 360f, 210)
                    s == 2 && leaves.isNotEmpty() -> sprite(leaves, idx, x, y, W * (0.05f + 0.04f * f()), f() * 360f, 235)
                    s == 3 && flakes.isNotEmpty() -> sprite(flakes, idx, x, y, W * (0.02f + 0.04f * f()), f() * 360f, 225)
                    else -> {
                        val rad = W * (0.006f + 0.012f * f())
                        p.color = when (s) {
                            0 -> hsv(335f, .35f, 1f)
                            1 -> if (r.nextBoolean()) hsv(50f, .85f, 1f) else Color.WHITE
                            2 -> hsv(10f + f() * 35f, .85f, .95f)
                            else -> Color.WHITE
                        }
                        p.alpha = 150 + r.nextInt(100)
                        if (s == 2) {
                            c.save()
                            c.translate(x, y)
                            c.rotate(f() * 180f)
                            c.drawOval(RectF(-rad * 1.6f, -rad, rad * 1.6f, rad), p)
                            c.restore()
                        } else c.drawCircle(x, y, rad, p)
                    }
                }
            }
            useBase()
        }

        fun watercolor() {
            useLayer()
            repeat(9) { glow(f() * W, f() * H, W * (0.3f + 0.4f * f()), hsv(hue + f() * 90f - 45f, 0.55f, 1f), 150 + r.nextInt(60)) }
            p.color = Color.WHITE
            p.alpha = 40
            repeat(40) { c.drawCircle(f() * W, f() * H, W * (0.004f + 0.01f * f()), p) }
            useBase()
        }

        fun abstractArt() {
            useLayer()
            when (v % 3) {
                0 -> repeat(7) {
                    val rad = W * (0.2f + 0.4f * f())
                    val x = f() * W
                    val y = f() * H
                    p.shader = LinearGradient(x - rad, y - rad, x + rad, y + rad,
                        hsv(hue + f() * 90f, .7f, 1f, 150), hsv(hue + 40f + f() * 90f, .8f, .9f, 90), Shader.TileMode.CLAMP)
                    c.drawCircle(x, y, rad, p)
                    p.shader = null
                }
                1 -> {
                    c.save()
                    c.rotate(-25f, W / 2f, H / 2f)
                    for (i in -2..9) {
                        p.color = hsv(hue + i * 18f, .8f, .95f)
                        p.alpha = 70
                        c.drawRect(-W, i * H / 6f, 2f * W, i * H / 6f + H / 12f, p)
                    }
                    c.restore()
                }
                else -> {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = W * 0.02f
                    for (k in 1..14) {
                        p.color = hsv(hue + k * 12f, .8f, 1f)
                        p.alpha = 100
                        c.drawCircle(W * .5f, H * .4f, k * W * 0.09f, p)
                    }
                    p.style = Paint.Style.FILL
                }
            }
            useBase()
        }

        fun starry() {
            if (v % 3 == 0) {
                for (i in 0 until 3) {
                    val y0 = H * (0.12f + 0.12f * i)
                    val amp = H * 0.05f
                    val ph = f() * 6f
                    val path = Path()
                    path.moveTo(0f, y0)
                    var x = 0f
                    while (x <= W) { path.lineTo(x, y0 + amp * sin(x / W * 6.283f * 1.5f + ph)); x += W / 40f }
                    x = W
                    while (x >= 0f) { path.lineTo(x, y0 + H * 0.22f + amp * sin(x / W * 6.283f * 1.5f + ph + 1f)); x -= W / 40f }
                    path.close()
                    p.shader = LinearGradient(0f, y0, 0f, y0 + H * 0.25f,
                        intArrayOf(hsv(150f + i * 40f, .7f, 1f, 0), hsv(150f + i * 40f, .7f, 1f, 90), hsv(170f + i * 40f, .7f, 1f, 0)),
                        null, Shader.TileMode.CLAMP)
                    c.drawPath(path, p)
                    p.shader = null
                }
            }
            repeat(140) {
                p.color = Color.WHITE
                p.alpha = 90 + r.nextInt(165)
                c.drawCircle(f() * W, f() * H * 0.9f, u * (0.8f + 2f * f()), p)
            }
            if (v % 2 == 0) {
                glow(W * .72f, H * .18f, W * .3f, hsv(55f, .2f, 1f), 120)
                p.color = hsv(55f, .15f, 1f)
                c.drawCircle(W * .72f, H * .18f, W * .07f, p)
            }
            ridge(H * 0.86f, H * 0.05f, 1.4f, f() * 6f, hsv(hue, .6f, .13f))
            ridge(H * 0.93f, H * 0.04f, 2.1f, f() * 6f, hsv(hue, .6f, .07f))
        }

        fun ocean() {
            val hz = H * 0.46f
            glow(W * .5f, hz, W * .7f, hsv(45f, .3f, 1f), 200)
            p.shader = LinearGradient(0f, hz, 0f, H, hsv(hue, .65f, .8f), hsv(hue + 12f, .85f, .28f), Shader.TileMode.CLAMP)
            c.drawRect(0f, hz, W, H, p)
            p.shader = null
            if (v % 2 == 0) {
                p.color = Color.WHITE
                p.alpha = 90
                c.drawCircle(W * .5f, hz - W * 0.02f, W * 0.07f, p)
            }
            for (i in 0 until 7) ridge(hz + H * (0.02f + i * 0.075f), H * 0.012f, 2f + f() * 4f, f() * 6f, Color.argb(22, 255, 255, 255))
        }

        fun flowers() {
            repeat(5) { glow(f() * W, f() * H, W * (0.3f + 0.3f * f()), Color.WHITE, 90) }
            val list = (0 until 18).map {
                floatArrayOf(f() * W, H * (0.25f + 0.75f * f()), W * (0.06f + 0.1f * f()), f() * 360f, f() * 50f - 25f)
            }.sortedBy { it[1] }
            useLayer()
            for (fl in list) {
                c.save()
                c.translate(fl[0], fl[1])
                c.rotate(fl[3])
                val col = hsv(hue + fl[4], .5f, 1f)
                for (k in 0 until 6) {
                    c.save()
                    c.rotate(k * 60f)
                    p.color = col
                    p.alpha = 235
                    c.drawOval(RectF(-fl[2] * 0.28f, -fl[2], fl[2] * 0.28f, 0f), p)
                    c.restore()
                }
                p.color = hsv(45f, .85f, 1f)
                c.drawCircle(0f, 0f, fl[2] * 0.22f, p)
                c.restore()
            }
            useBase()
        }

        fun storybook() {
            val sx = W * (0.2f + 0.6f * f())
            val sy = H * (0.12f + 0.08f * f())
            glow(sx, sy, W * 0.6f, hsv(48f, .3f, 1f), 190)
            p.color = hsv(48f, .15f, 1f)
            c.drawCircle(sx, sy, W * 0.06f, p)
            useLayer()
            repeat(5) {
                val cx = f() * W
                val cy = H * (0.08f + 0.3f * f())
                val cs = W * (0.06f + 0.05f * f())
                p.color = Color.WHITE
                p.alpha = 235
                c.drawCircle(cx, cy, cs, p)
                c.drawCircle(cx + cs * 1.1f, cy + cs * .15f, cs * .85f, p)
                c.drawCircle(cx - cs * 1.1f, cy + cs * .2f, cs * .8f, p)
                c.drawCircle(cx + cs * .3f, cy - cs * .4f, cs * .8f, p)
            }
            useBase()
            ridge(H * .58f, H * .06f, 1.2f, f() * 6f, hsv(135f, .3f, .92f))
            val mb = H * .72f
            val ma = H * .05f
            val mf = 1.6f
            val mp = f() * 6f
            ridge(mb, ma, mf, mp, hsv(125f, .48f, .78f))
            val trees = Sprites.get(ctx, "tree")
            repeat(6) { idx ->
                val x = f() * W
                val y = ridgeY(x, mb, ma, mf, mp)
                if (trees.isNotEmpty()) {
                    treeSprite(trees, idx, x, y + H * 0.01f, H * (0.10f + 0.06f * f()))
                } else {
                    val ts = W * (0.03f + 0.03f * f())
                    p.color = hsv(25f, .6f, .35f)
                    c.drawRect(x - ts * .12f, y - ts * .8f, x + ts * .12f, y + ts * .1f, p)
                    p.color = hsv(115f, .6f, .42f)
                    c.drawCircle(x, y - ts * 1.5f, ts, p)
                }
            }
            ridge(H * .87f, H * .05f, 1.5f, f() * 6f, hsv(105f, .6f, .62f))
        }
    }
}
