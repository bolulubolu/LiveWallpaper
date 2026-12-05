package com.example.livewallpaper

import android.content.Context
import android.graphics.*
import java.io.File
import kotlin.math.*
import kotlin.random.Random

/** Draws background + animated elements. Shared by the wallpaper service and the in-app preview. */
class Renderer(private val ctx: Context) {
    private class P(
        var x: Float = 0f, var y: Float = 0f, var size: Float = 0f, var vx: Float = 0f, var vy: Float = 0f,
        var phase: Float = 0f, var color: Int = Color.WHITE, var life: Float = 1f
    )
    private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val color: Int)

    private var w = 0
    private var h = 0
    private var u = 1f
    private var profile = Profile()
    private var saver = false
    private var bg: Bitmap? = null
    private var bgKey = ""
    private var t = 0f
    private var lastTime = 0L
    private var animated = false
    private var nextBurst = 1f
    private var twinkle = FloatArray(0)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()
    private val heart = Backgrounds.heartPath()
    private val star = Path().apply {
        moveTo(0f, -1f); quadTo(0.12f, -0.12f, 1f, 0f); quadTo(0.12f, 0.12f, 0f, 1f)
        quadTo(-0.12f, 0.12f, -1f, 0f); quadTo(-0.12f, -0.12f, 0f, -1f); close()
    }
    private val parts = Array(Elements.COUNT) { ArrayList<P>() }
    private val sparks = ArrayList<Spark>()

    private val fogPaint = glowPaint(Color.WHITE, 120)
    private val cloudPaint = glowPaint(Color.WHITE, 210)
    private val fireflyPaint = glowPaint(0xFFFFF176.toInt(), 255)
    private var orbPaints: List<Paint> = emptyList()

    private val pink = intArrayOf(0xFFFF6FA5.toInt(), 0xFFFF9EC4.toInt(), 0xFFFFFFFF.toInt(), 0xFFE040FB.toInt(), 0xFFFF4081.toInt())
    private val petalColors = intArrayOf(0xFFFFC1D6.toInt(), 0xFFFFE0EA.toInt(), 0xFFFFADC8.toInt(), 0xFFFFFFFF.toInt())
    private val fireColors = intArrayOf(0xFFFF5252.toInt(), 0xFFFFD740.toInt(), 0xFF69F0AE.toInt(), 0xFF40C4FF.toInt(), 0xFFE040FB.toInt(), 0xFFFFFFFF.toInt())
    private val gold = 0xFFFFE082.toInt()

    val frameDelay: Long get() = if (saver) 66L else 33L

    private fun glowPaint(col: Int, alpha: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, (col and 0xFFFFFF) or (alpha shl 24), col and 0xFFFFFF, Shader.TileMode.CLAMP)
    }

    private fun shiftHue(color: Int, deg: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + deg + 720f) % 360f
        return Color.HSVToColor(hsv)
    }

    fun configure(p: Profile, width: Int, height: Int, powerSave: Boolean) {
        profile = p
        saver = powerSave
        if (width <= 0 || height <= 0) return
        w = width; h = height; u = width / 1080f
        val extra = if (p.bg < 0) File(ctx.filesDir, "bg.jpg").lastModified() else 0L
        val key = "${p.bg}:${p.hue}:$w:$h:$extra"
        if (key != bgKey) {
            bg = Backgrounds.render(ctx, p.bg, w, h, p.hue)
            bgKey = key
        }
        val pal = Backgrounds.palette(max(p.bg, 0))
        orbPaints = (0..2).map { glowPaint(shiftHue(pal[2], (p.hue + it * 50).toFloat()), 130) }
        animated = p.bg >= 0 && p.bg % 2 == 0 && !saver
        if (twinkle.isEmpty()) twinkle = FloatArray(90) { Random.nextFloat() }
        rebuild()
    }

    private fun rebuild() {
        parts.forEach { it.clear() }
        sparks.clear()
        nextBurst = 1f
        val scale = profile.amount / 100f * (if (saver) 0.4f else 1f)
        for (i in 0 until Elements.COUNT) {
            if (!Elements.has(profile.elements, i)) continue
            if (i == Elements.FIREWORKS) continue
            if (saver && i == Elements.FOG) continue
            val n = if (scale <= 0f) 0 else max(1, (Elements.MAX[i] * scale).toInt())
            repeat(n) { parts[i].add(spawn(i, true)) }
        }
    }

    private fun spawn(type: Int, initial: Boolean): P {
        val p = P()
        val rnd = Random
        p.phase = rnd.nextFloat() * 6.28f
        p.x = rnd.nextFloat() * w
        val ry = rnd.nextFloat() * h
        when (type) {
            Elements.HEARTS -> {
                p.size = w * (0.03f + rnd.nextFloat() * 0.07f)
                p.vy = -(1.5f + rnd.nextFloat() * 2.5f) * u
                p.color = pink[rnd.nextInt(pink.size)]
                p.life = 0.45f + rnd.nextFloat() * 0.5f
                p.y = if (initial) ry else h + p.size
            }
            Elements.BUBBLES -> {
                p.size = w * (0.012f + rnd.nextFloat() * 0.05f)
                p.vy = -(1.2f + rnd.nextFloat() * 2.2f) * u
                p.y = if (initial) ry else h + p.size
            }
            Elements.SNOW -> {
                p.size = w * (0.003f + rnd.nextFloat() * 0.007f)
                p.vy = (1.5f + rnd.nextFloat() * 2f) * u
                p.y = ry
            }
            Elements.PETALS -> {
                p.size = w * (0.01f + rnd.nextFloat() * 0.015f)
                p.vy = (1.2f + rnd.nextFloat() * 1.5f) * u
                p.color = petalColors[rnd.nextInt(petalColors.size)]
                p.y = ry
            }
            Elements.SPARKLES -> {
                p.size = w * (0.012f + rnd.nextFloat() * 0.02f)
                p.life = rnd.nextFloat()
                p.vx = 0.006f + rnd.nextFloat() * 0.014f
                p.y = ry
                p.color = if (rnd.nextBoolean()) Color.WHITE else gold
            }
            Elements.FIREFLIES -> {
                p.size = w * (0.012f + rnd.nextFloat() * 0.02f)
                p.y = ry
            }
            Elements.FOG -> {
                p.size = w * (0.6f + rnd.nextFloat() * 0.5f)
                p.y = h * (0.3f + 0.65f * rnd.nextFloat())
                p.vx = (0.25f + rnd.nextFloat() * 0.5f) * u * (if (rnd.nextBoolean()) 1 else -1)
                p.life = 0.6f + 0.4f * rnd.nextFloat()
            }
        }
        return p
    }

    fun draw(c: Canvas) {
        if (w <= 0) return
        val now = System.nanoTime()
        val dt = if (lastTime == 0L) frameDelay.toFloat() else ((now - lastTime) / 1_000_000f).coerceIn(1f, 100f)
        lastTime = now
        val step = profile.speed / 50f * (dt / 33f)
        t += 0.03f * step

        val b = bg
        if (b != null) c.drawBitmap(b, 0f, 0f, null) else c.drawColor(Color.BLACK)
        if (animated) drawDynamic(c)

        paint.shader = null
        paint.style = Paint.Style.FILL
        fog(c, step)
        fireflies(c, step)
        bubbles(c, step)
        snow(c, step)
        petals(c, step)
        hearts(c, step)
        sparkles(c, step)
        fireworks(c, dt, step)
    }

    // ---- moving background layers -------------------------------------------------------------
    private fun drawDynamic(c: Canvas) {
        when (max(profile.bg, 0) / 10) {
            0, 1, 4, 5 -> for (i in 0..2) {
                val x = w * (0.5f + 0.4f * sin(t * 0.5f + i * 2.1f))
                val y = h * (0.5f + 0.4f * cos(t * 0.37f + i * 1.7f))
                c.save(); c.translate(x, y); c.scale(w * 0.7f, w * 0.7f)
                c.drawCircle(0f, 0f, 1f, orbPaints[i]); c.restore()
            }
            2, 3, 8, 9 -> for (i in 0..3) {
                val span = w * 1.8f
                val x = ((t * 40f * u * (0.6f + i * 0.25f) + i * w * 0.45f) % span) - w * 0.4f
                val y = h * (0.1f + 0.13f * i)
                c.save(); c.translate(x, y); c.scale(w * 0.4f, w * 0.14f)
                c.drawCircle(0f, 0f, 1f, cloudPaint); c.restore()
            }
            6 -> {
                paint.color = Color.WHITE
                var i = 0
                while (i + 2 < twinkle.size) {
                    val a = 0.5f + 0.5f * sin(t * 2.2f + twinkle[i + 2] * 6.28f)
                    paint.alpha = (60 + 195 * a).toInt()
                    c.drawCircle(twinkle[i] * w, twinkle[i + 1] * h * 0.85f, (1.5f + 2.5f * a) * u, paint)
                    i += 3
                }
            }
            7 -> for (l in 0 until 2) {
                path.reset()
                path.moveTo(0f, h.toFloat())
                val base = h * (0.62f + 0.12f * l)
                var x = 0f
                while (x <= w + 12f) {
                    path.lineTo(x, base + sin(x / w * 6.283f * (1.6f + l * 0.5f) + t * (1.2f + l * 0.6f)) * h * 0.012f)
                    x += 12f
                }
                path.lineTo(w.toFloat(), h.toFloat())
                path.close()
                paint.color = Color.WHITE
                paint.alpha = 38
                c.drawPath(path, paint)
            }
        }
        paint.style = Paint.Style.FILL
    }

    // ---- elements -------------------------------------------------------------------------------
    private fun fog(c: Canvas, step: Float) {
        for (p in parts[Elements.FOG]) {
            p.x += p.vx * step
            if (p.vx > 0 && p.x - p.size > w) p.x = -p.size
            else if (p.vx < 0 && p.x + p.size < 0) p.x = w + p.size
            fogPaint.alpha = (255 * p.life).toInt()
            c.save(); c.translate(p.x, p.y); c.scale(p.size, p.size * 0.45f)
            c.drawCircle(0f, 0f, 1f, fogPaint); c.restore()
        }
    }

    private fun fireflies(c: Canvas, step: Float) {
        for (p in parts[Elements.FIREFLIES]) {
            p.x += cos(t * 0.7f + p.phase) * 1.4f * u * step
            p.y += sin(t * 0.5f + p.phase * 1.3f) * 1.1f * u * step
            if (p.x < 0) p.x += w
            if (p.x > w) p.x -= w
            if (p.y < 0) p.y += h
            if (p.y > h) p.y -= h
            val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 2f + p.phase))
            c.save(); c.translate(p.x, p.y); c.scale(p.size * 2.5f, p.size * 2.5f)
            fireflyPaint.alpha = (255 * a).toInt()
            c.drawCircle(0f, 0f, 1f, fireflyPaint); c.restore()
            paint.color = 0xFFFFFFE0.toInt()
            paint.alpha = (255 * a).toInt()
            c.drawCircle(p.x, p.y, p.size * 0.3f, paint)
        }
    }

    private fun bubbles(c: Canvas, step: Float) {
        for (p in parts[Elements.BUBBLES]) {
            p.y += p.vy * step
            if (p.y < -p.size) { p.y = h + p.size; p.x = Random.nextFloat() * w }
            val x = p.x + sin(t + p.phase) * p.size * 0.6f
            paint.style = Paint.Style.FILL; paint.color = Color.WHITE; paint.alpha = 32
            c.drawCircle(x, p.y, p.size, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = max(1.5f * u, p.size * 0.05f); paint.alpha = 140
            c.drawCircle(x, p.y, p.size, paint)
            paint.style = Paint.Style.FILL; paint.alpha = 170
            c.drawCircle(x - p.size * 0.35f, p.y - p.size * 0.35f, p.size * 0.14f, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun snow(c: Canvas, step: Float) {
        paint.color = Color.WHITE
        paint.alpha = 225
        for (p in parts[Elements.SNOW]) {
            p.y += p.vy * step
            if (p.y - p.size > h) { p.y = -p.size; p.x = Random.nextFloat() * w }
            c.drawCircle(p.x + sin(t + p.phase) * 18f * u, p.y, p.size, paint)
        }
    }

    private fun petals(c: Canvas, step: Float) {
        for (p in parts[Elements.PETALS]) {
            p.y += p.vy * step
            if (p.y - p.size > h) { p.y = -p.size; p.x = Random.nextFloat() * w }
            paint.color = p.color
            paint.alpha = 230
            c.save()
            c.translate(p.x + sin(t * 0.8f + p.phase) * 40f * u, p.y)
            c.rotate(t * 40f + p.phase * 57f)
            rect.set(-p.size, -p.size * 0.55f, p.size, p.size * 0.55f)
            c.drawOval(rect, paint)
            c.restore()
        }
    }

    private fun hearts(c: Canvas, step: Float) {
        for (p in parts[Elements.HEARTS]) {
            p.y += p.vy * step
            if (p.y < -p.size) { p.y = h + p.size; p.x = Random.nextFloat() * w }
            val x = p.x + sin(t * 1.5f + p.phase) * p.size * 0.5f
            c.save(); c.translate(x, p.y); c.rotate(sin(t + p.phase) * 15f); c.scale(p.size, p.size)
            paint.color = p.color; paint.alpha = (255 * p.life).toInt()
            c.drawPath(heart, paint)
            paint.color = Color.WHITE; paint.alpha = (110 * p.life).toInt()
            rect.set(-0.34f, -0.34f, -0.1f, -0.2f)
            c.drawOval(rect, paint)
            c.restore()
        }
    }

    private fun sparkles(c: Canvas, step: Float) {
        for (p in parts[Elements.SPARKLES]) {
            p.life += p.vx * step
            if (p.life >= 1f) {
                p.life = 0f
                p.x = Random.nextFloat() * w
                p.y = Random.nextFloat() * h
                p.color = if (Random.nextBoolean()) Color.WHITE else gold
            }
            val a = sin(PI.toFloat() * p.life)
            val s = p.size * (0.4f + 0.6f * a)
            c.save(); c.translate(p.x, p.y); c.rotate(p.phase * 20f + p.life * 45f); c.scale(s, s)
            paint.color = p.color; paint.alpha = (255 * a).toInt()
            c.drawPath(star, paint)
            c.restore()
        }
    }

    private fun fireworks(c: Canvas, dt: Float, step: Float) {
        if (Elements.has(profile.elements, Elements.FIREWORKS) && !saver && profile.amount > 0) {
            nextBurst -= dt / 1000f * (profile.speed / 50f)
            if (nextBurst <= 0f) {
                val cx = w * (0.15f + 0.7f * Random.nextFloat())
                val cy = h * (0.12f + 0.35f * Random.nextFloat())
                val col = fireColors[Random.nextInt(fireColors.size)]
                val n = 36
                for (i in 0 until n) {
                    val ang = i * 6.283f / n + Random.nextFloat() * 0.1f
                    val spd = (4f + Random.nextFloat() * 2f) * u
                    sparks.add(Spark(cx, cy, cos(ang) * spd, sin(ang) * spd, 1f, col))
                }
                nextBurst = (3.5f - 3f * profile.amount / 100f).coerceAtLeast(0.6f) + Random.nextFloat() * 1.5f
            }
        }
        paint.style = Paint.Style.FILL
        val it = sparks.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.x += s.vx * step
            s.y += s.vy * step
            s.vy += 0.08f * u * step
            s.vx *= 0.985f
            s.vy *= 0.985f
            s.life -= 0.012f * step
            if (s.life <= 0f) it.remove() else {
                paint.color = s.color
                paint.alpha = (255 * s.life).toInt()
                c.drawCircle(s.x, s.y, 3.5f * u * (0.5f + s.life), paint)
            }
        }
    }
}
