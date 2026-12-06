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
    private class Meteor(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float)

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
    private var nextMeteor = 0.8f
    private var twinkle = FloatArray(0)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    private val path = Path()
    private val rect = RectF()
    private val heart = Backgrounds.heartPath()
    private val star = Path().apply {
        moveTo(0f, -1f); quadTo(0.12f, -0.12f, 1f, 0f); quadTo(0.12f, 0.12f, 0f, 1f)
        quadTo(-0.12f, 0.12f, -1f, 0f); quadTo(-0.12f, -0.12f, 0f, -1f); close()
    }
    private val parts = Array(Elements.COUNT) { ArrayList<P>() }
    private val sparks = ArrayList<Spark>()
    private val meteors = ArrayList<Meteor>()

    private var fogPaint = glowPaint(Color.WHITE, 120)
    private var fireflyPaint = glowPaint(0xFFFFF176.toInt(), 255)
    private var meteorGlow = glowPaint(Color.WHITE, 200)
    private val cloudPaint = glowPaint(Color.WHITE, 235)
    private val cloudShadow = glowPaint(0xFF78909C.toInt(), 80)
    private var orbPaints: List<Paint> = emptyList()

    private var petalSprites: List<Bitmap> = emptyList()
    private var snowSprites: List<Bitmap> = emptyList()
    private var petalFilter: ColorFilter? = null
    private var snowFilter: ColorFilter? = null

    private val pink = intArrayOf(0xFFFF6FA5.toInt(), 0xFFFF9EC4.toInt(), 0xFFFFFFFF.toInt(), 0xFFE040FB.toInt(), 0xFFFF4081.toInt())
    private val petalColors = intArrayOf(0xFFFFC1D6.toInt(), 0xFFFFE0EA.toInt(), 0xFFFFADC8.toInt(), 0xFFFFFFFF.toInt())
    private val fireColors = intArrayOf(0xFFFF5252.toInt(), 0xFFFFD740.toInt(), 0xFF69F0AE.toInt(), 0xFF40C4FF.toInt(), 0xFFE040FB.toInt(), 0xFFFFFFFF.toInt())
    private val butterflyColors = intArrayOf(0xFFFFB74D.toInt(), 0xFFFF80AB.toInt(), 0xFF4FC3F7.toInt(), 0xFFFFF176.toInt(), 0xFFCE93D8.toInt())
    private val gold = 0xFFFFE082.toInt()

    /** Power saving = lower frame rate + fewer elements. Nothing is switched off any more. */
    val frameDelay: Long get() = if (saver) 80L else 33L

    private fun glowPaint(col: Int, alpha: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, (col and 0xFFFFFF) or (alpha shl 24), col and 0xFFFFFF, Shader.TileMode.CLAMP)
    }

    /** Saturated, bright version of [color] rotated by [deg] degrees of hue (so moving glows are clearly visible). */
    private fun vivid(color: Int, deg: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + deg + 720f) % 360f
        hsv[1] = max(hsv[1], 0.55f)
        hsv[2] = 1f
        return Color.HSVToColor(hsv)
    }

    // per-element helpers: user colour override, opacity, speed
    private fun cfg(i: Int) = profile.cfg[i]
    private fun tint(i: Int, def: Int): Int { val c = profile.cfg[i].color; return if (c != 0) c else def }
    private fun al(i: Int, a: Int): Int = (a * profile.cfg[i].alpha / 100).coerceIn(0, 255)
    private fun stepOf(i: Int, k: Float) = profile.cfg[i].speed / 50f * k
    private fun filterFor(i: Int): ColorFilter? {
        val c = profile.cfg[i].color
        return if (c != 0) PorterDuffColorFilter(c, PorterDuff.Mode.SRC_IN) else null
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
        orbPaints = (0..2).map { glowPaint(vivid(pal[0], (p.hue + it * 40).toFloat()), 170) }
        fogPaint = glowPaint(tint(Elements.FOG, Color.WHITE), 120)
        fireflyPaint = glowPaint(tint(Elements.FIREFLIES, 0xFFFFF176.toInt()), 255)
        meteorGlow = glowPaint(tint(Elements.METEORS, Color.WHITE), 200)
        petalSprites = Sprites.get(ctx, "petal")
        snowSprites = Sprites.get(ctx, "snowflake")
        petalFilter = filterFor(Elements.PETALS)
        snowFilter = filterFor(Elements.SNOW)
        animated = p.bg >= 0 && p.bg % 2 == 0      // even-numbered backgrounds move
        if (twinkle.isEmpty()) twinkle = FloatArray(90) { Random.nextFloat() }
        rebuild()
    }

    private fun rebuild() {
        parts.forEach { it.clear() }
        sparks.clear()
        meteors.clear()
        nextBurst = 1f
        nextMeteor = 0.8f
        val saverScale = if (saver) 0.5f else 1f
        for (i in 0 until Elements.COUNT) {
            if (!Elements.has(profile.elements, i)) continue
            if (i == Elements.FIREWORKS || i == Elements.METEORS) continue
            val amt = profile.cfg[i].amount / 100f * saverScale
            val n = if (amt <= 0f) 0 else max(1, (Elements.MAX[i] * amt).toInt())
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
            Elements.BUTTERFLIES -> {
                p.size = w * (0.028f + rnd.nextFloat() * 0.02f)
                p.vx = rnd.nextFloat() * 6.28f              // heading (radians)
                p.vy = (1.0f + rnd.nextFloat() * 0.8f) * u  // flight speed
                p.color = butterflyColors[rnd.nextInt(butterflyColors.size)]
                p.y = ry
            }
        }
        return p
    }

    fun draw(c: Canvas) {
        if (w <= 0) return
        val now = System.nanoTime()
        val dt = if (lastTime == 0L) frameDelay.toFloat() else ((now - lastTime) / 1_000_000f).coerceIn(1f, 150f)
        lastTime = now
        val k = dt / 33f
        t += 0.03f * k

        val b = bg
        if (b != null) c.drawBitmap(b, 0f, 0f, null) else c.drawColor(Color.BLACK)
        if (animated) drawDynamic(c)

        paint.shader = null
        paint.colorFilter = null
        paint.style = Paint.Style.FILL
        fog(c, k)
        fireflies(c, k)
        bubbles(c, k)
        snow(c, k)
        petals(c, k)
        butterflies(c, k)
        hearts(c, k)
        sparkles(c, k)
        meteorShower(c, dt, k)
        fireworks(c, dt, k)
    }

    private fun drawSprite(c: Canvas, b: Bitmap, x: Float, y: Float, size: Float, rot: Float, alpha: Int, filter: ColorFilter?) {
        c.save()
        c.translate(x, y)
        c.rotate(rot)
        val s = size / max(b.width, b.height)
        c.scale(s, s)
        paint.alpha = alpha
        paint.colorFilter = filter
        c.drawBitmap(b, -b.width / 2f, -b.height / 2f, paint)
        paint.colorFilter = null
        c.restore()
    }

    // ---- moving background layers (clearly visible) ---------------------------------------------
    private fun drawDynamic(c: Canvas) {
        when (max(profile.bg, 0) / 10) {
            0, 1, 4, 5 -> for (i in 0..2) {          // big colour glows drifting across the screen
                val x = w * (0.5f + 0.42f * sin(t * 0.9f + i * 2.1f))
                val y = h * (0.5f + 0.42f * cos(t * 0.65f + i * 1.7f))
                c.save(); c.translate(x, y); c.scale(w * 0.6f, w * 0.6f)
                c.drawCircle(0f, 0f, 1f, orbPaints[i]); c.restore()
            }
            2, 3, 8, 9 -> for (i in 0..3) {          // clouds drifting sideways
                val span = w * 1.8f
                val x = ((t * 120f * u * (0.6f + i * 0.25f) + i * w * 0.45f) % span) - w * 0.4f
                val y = h * (0.1f + 0.13f * i) + sin(t * 0.8f + i) * h * 0.01f
                c.save(); c.translate(x, y + w * 0.015f); c.scale(w * 0.4f, w * 0.14f)
                c.drawCircle(0f, 0f, 1f, cloudShadow); c.restore()
                c.save(); c.translate(x, y); c.scale(w * 0.4f, w * 0.14f)
                c.drawCircle(0f, 0f, 1f, cloudPaint); c.restore()
            }
            6 -> {                                   // twinkling stars
                paint.color = Color.WHITE
                var i = 0
                while (i + 2 < twinkle.size) {
                    val a = 0.5f + 0.5f * sin(t * 2.6f + twinkle[i + 2] * 6.28f)
                    paint.alpha = (50 + 205 * a).toInt()
                    c.drawCircle(twinkle[i] * w, twinkle[i + 1] * h * 0.85f, (2f + 3f * a) * u, paint)
                    i += 3
                }
            }
            7 -> for (l in 0 until 2) {              // rolling waves
                path.reset()
                path.moveTo(0f, h.toFloat())
                val base = h * (0.62f + 0.12f * l)
                var x = 0f
                while (x <= w + 12f) {
                    path.lineTo(x, base + sin(x / w * 6.283f * (1.6f + l * 0.5f) + t * (2.2f + l * 0.8f)) * h * 0.02f)
                    x += 12f
                }
                path.lineTo(w.toFloat(), h.toFloat())
                path.close()
                paint.color = Color.WHITE
                paint.alpha = 60
                c.drawPath(path, paint)
            }
        }
        paint.style = Paint.Style.FILL
    }

    // ---- elements -------------------------------------------------------------------------------
    private fun fog(c: Canvas, k: Float) {
        val step = stepOf(Elements.FOG, k)
        for (p in parts[Elements.FOG]) {
            p.x += p.vx * step
            if (p.vx > 0 && p.x - p.size > w) p.x = -p.size
            else if (p.vx < 0 && p.x + p.size < 0) p.x = w + p.size
            fogPaint.alpha = al(Elements.FOG, (255 * p.life).toInt())
            c.save(); c.translate(p.x, p.y); c.scale(p.size, p.size * 0.45f)
            c.drawCircle(0f, 0f, 1f, fogPaint); c.restore()
        }
    }

    private fun fireflies(c: Canvas, k: Float) {
        val step = stepOf(Elements.FIREFLIES, k)
        for (p in parts[Elements.FIREFLIES]) {
            p.x += cos(t * 0.7f + p.phase) * 1.4f * u * step
            p.y += sin(t * 0.5f + p.phase * 1.3f) * 1.1f * u * step
            if (p.x < 0) p.x += w
            if (p.x > w) p.x -= w
            if (p.y < 0) p.y += h
            if (p.y > h) p.y -= h
            val a = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 2f + p.phase))
            c.save(); c.translate(p.x, p.y); c.scale(p.size * 2.5f, p.size * 2.5f)
            fireflyPaint.alpha = al(Elements.FIREFLIES, (255 * a).toInt())
            c.drawCircle(0f, 0f, 1f, fireflyPaint); c.restore()
            paint.color = tint(Elements.FIREFLIES, 0xFFFFFFE0.toInt())
            paint.alpha = al(Elements.FIREFLIES, (255 * a).toInt())
            c.drawCircle(p.x, p.y, p.size * 0.3f, paint)
        }
    }

    private fun bubbles(c: Canvas, k: Float) {
        val step = stepOf(Elements.BUBBLES, k)
        val col = tint(Elements.BUBBLES, Color.WHITE)
        for (p in parts[Elements.BUBBLES]) {
            p.y += p.vy * step
            if (p.y < -p.size) { p.y = h + p.size; p.x = Random.nextFloat() * w }
            val x = p.x + sin(t + p.phase) * p.size * 0.6f
            paint.style = Paint.Style.FILL; paint.color = col; paint.alpha = al(Elements.BUBBLES, 32)
            c.drawCircle(x, p.y, p.size, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = max(1.5f * u, p.size * 0.05f); paint.alpha = al(Elements.BUBBLES, 140)
            c.drawCircle(x, p.y, p.size, paint)
            paint.style = Paint.Style.FILL; paint.color = Color.WHITE; paint.alpha = al(Elements.BUBBLES, 170)
            c.drawCircle(x - p.size * 0.35f, p.y - p.size * 0.35f, p.size * 0.14f, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun snow(c: Canvas, k: Float) {
        val step = stepOf(Elements.SNOW, k)
        paint.style = Paint.Style.FILL
        paint.color = tint(Elements.SNOW, Color.WHITE)
        for (p in parts[Elements.SNOW]) {
            p.y += p.vy * step
            if (p.y - p.size > h) { p.y = -p.size; p.x = Random.nextFloat() * w }
            val x = p.x + sin(t + p.phase) * 18f * u
            if (snowSprites.isNotEmpty()) {
                val b = snowSprites[(p.phase * 10f).toInt() % snowSprites.size]
                drawSprite(c, b, x, p.y, p.size * 4.5f, t * 20f + p.phase * 57f, al(Elements.SNOW, 235), snowFilter)
            } else {
                paint.color = tint(Elements.SNOW, Color.WHITE)
                paint.alpha = al(Elements.SNOW, 225)
                c.drawCircle(x, p.y, p.size, paint)
            }
        }
    }

    private fun petals(c: Canvas, k: Float) {
        val step = stepOf(Elements.PETALS, k)
        for (p in parts[Elements.PETALS]) {
            p.y += p.vy * step
            if (p.y - p.size > h) { p.y = -p.size; p.x = Random.nextFloat() * w }
            val x = p.x + sin(t * 0.8f + p.phase) * 40f * u
            if (petalSprites.isNotEmpty()) {
                val b = petalSprites[(p.phase * 10f).toInt() % petalSprites.size]
                drawSprite(c, b, x, p.y, p.size * 2.8f, t * 40f + p.phase * 57f, al(Elements.PETALS, 235), petalFilter)
            } else {
                paint.color = tint(Elements.PETALS, p.color)
                paint.alpha = al(Elements.PETALS, 230)
                c.save()
                c.translate(x, p.y)
                c.rotate(t * 40f + p.phase * 57f)
                rect.set(-p.size, -p.size * 0.55f, p.size, p.size * 0.55f)
                c.drawOval(rect, paint)
                c.restore()
            }
        }
    }

    private fun butterflies(c: Canvas, k: Float) {
        val step = stepOf(Elements.BUTTERFLIES, k)
        for (p in parts[Elements.BUTTERFLIES]) {
            p.vx += sin(t * 0.9f + p.phase * 3f) * 0.07f * step
            p.x += cos(p.vx) * p.vy * step
            p.y += sin(p.vx) * p.vy * step
            if (p.x < -p.size) p.x = w + p.size
            else if (p.x > w + p.size) p.x = -p.size
            if (p.y < -p.size) p.y = h + p.size
            else if (p.y > h + p.size) p.y = -p.size
            val flap = max(0.15f, abs(sin(t * 9f + p.phase * 5f)))
            val s = p.size
            val col = tint(Elements.BUTTERFLIES, p.color)
            c.save()
            c.translate(p.x, p.y)
            c.rotate(p.vx * 57.2958f + 90f)
            for (side in intArrayOf(-1, 1)) {
                c.save()
                c.scale(side * flap, 1f)
                paint.color = col; paint.alpha = al(Elements.BUTTERFLIES, 235)
                rect.set(0f, -0.95f * s, s, 0.05f * s); c.drawOval(rect, paint)
                rect.set(0f, -0.05f * s, 0.7f * s, 0.85f * s); c.drawOval(rect, paint)
                paint.color = Color.WHITE; paint.alpha = al(Elements.BUTTERFLIES, 120)
                c.drawCircle(0.55f * s, -0.5f * s, 0.14f * s, paint)
                c.restore()
            }
            paint.color = 0xFF4A3B47.toInt(); paint.alpha = al(Elements.BUTTERFLIES, 240)
            rect.set(-0.07f * s, -0.55f * s, 0.07f * s, 0.65f * s); c.drawOval(rect, paint)
            c.restore()
        }
    }

    private fun hearts(c: Canvas, k: Float) {
        val step = stepOf(Elements.HEARTS, k)
        for (p in parts[Elements.HEARTS]) {
            p.y += p.vy * step
            if (p.y < -p.size) { p.y = h + p.size; p.x = Random.nextFloat() * w }
            val x = p.x + sin(t * 1.5f + p.phase) * p.size * 0.5f
            c.save(); c.translate(x, p.y); c.rotate(sin(t + p.phase) * 15f); c.scale(p.size, p.size)
            paint.color = tint(Elements.HEARTS, p.color); paint.alpha = al(Elements.HEARTS, (255 * p.life).toInt())
            c.drawPath(heart, paint)
            paint.color = Color.WHITE; paint.alpha = al(Elements.HEARTS, (110 * p.life).toInt())
            rect.set(-0.34f, -0.34f, -0.1f, -0.2f)
            c.drawOval(rect, paint)
            c.restore()
        }
    }

    private fun sparkles(c: Canvas, k: Float) {
        val step = stepOf(Elements.SPARKLES, k)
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
            paint.color = tint(Elements.SPARKLES, p.color); paint.alpha = al(Elements.SPARKLES, (255 * a).toInt())
            c.drawPath(star, paint)
            c.restore()
        }
    }

    private fun meteorShower(c: Canvas, dt: Float, k: Float) {
        val cf = cfg(Elements.METEORS)
        val st = stepOf(Elements.METEORS, k)
        if (Elements.has(profile.elements, Elements.METEORS) && cf.amount > 0) {
            nextMeteor -= dt / 1000f * (cf.speed / 50f) * (if (saver) 0.5f else 1f)
            if (nextMeteor <= 0f) {
                val spd = (22f + Random.nextFloat() * 10f) * u
                val ang = 2.5f + Random.nextFloat() * 0.3f   // heading down-left
                meteors.add(Meteor(w * (0.3f + 0.8f * Random.nextFloat()), h * 0.35f * Random.nextFloat(),
                    cos(ang) * spd, sin(ang) * spd, 1f))
                nextMeteor = (5f - 4f * cf.amount / 100f).coerceAtLeast(0.8f) + Random.nextFloat() * 2f
            }
        }
        val iter = meteors.iterator()
        while (iter.hasNext()) {
            val m = iter.next()
            m.x += m.vx * st
            m.y += m.vy * st
            m.life -= 0.02f * st
            if (m.life <= 0f || m.x < -w * 0.3f || m.y > h) { iter.remove(); continue }
            val a = min(1f, m.life * 3f)
            val head = tint(Elements.METEORS, 0xFFFFFFFF.toInt())
            val tx = m.x - m.vx * 12f
            val ty = m.y - m.vy * 12f
            paint.shader = LinearGradient(m.x, m.y, tx, ty,
                (head and 0xFFFFFF) or (al(Elements.METEORS, (255 * a).toInt()) shl 24), head and 0xFFFFFF, Shader.TileMode.CLAMP)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f * u
            paint.strokeCap = Paint.Cap.ROUND
            c.drawLine(m.x, m.y, tx, ty, paint)
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.strokeCap = Paint.Cap.BUTT
            meteorGlow.alpha = al(Elements.METEORS, (255 * a).toInt())
            c.save(); c.translate(m.x, m.y); c.scale(22f * u, 22f * u)
            c.drawCircle(0f, 0f, 1f, meteorGlow); c.restore()
            paint.color = head
            paint.alpha = al(Elements.METEORS, (255 * a).toInt())
            c.drawCircle(m.x, m.y, 5f * u, paint)
        }
    }

    private fun fireworks(c: Canvas, dt: Float, k: Float) {
        val cf = cfg(Elements.FIREWORKS)
        val st = stepOf(Elements.FIREWORKS, k)
        if (Elements.has(profile.elements, Elements.FIREWORKS) && cf.amount > 0) {
            nextBurst -= dt / 1000f * (cf.speed / 50f) * (if (saver) 0.5f else 1f)
            if (nextBurst <= 0f) {
                val cx = w * (0.15f + 0.7f * Random.nextFloat())
                val cy = h * (0.12f + 0.35f * Random.nextFloat())
                val col = tint(Elements.FIREWORKS, fireColors[Random.nextInt(fireColors.size)])
                val n = if (saver) 24 else 48
                for (i in 0 until n) {
                    val ang = i * 6.283f / n + Random.nextFloat() * 0.1f
                    val spd = (6f + Random.nextFloat() * 3f) * u
                    sparks.add(Spark(cx, cy, cos(ang) * spd, sin(ang) * spd, 1f, col))
                }
                nextBurst = (3.5f - 3f * cf.amount / 100f).coerceAtLeast(0.6f) + Random.nextFloat() * 1.5f
            }
        }
        val iter = sparks.iterator()
        while (iter.hasNext()) {
            val s = iter.next()
            s.x += s.vx * st
            s.y += s.vy * st
            s.vy += 0.08f * u * st
            s.vx *= 0.985f
            s.vy *= 0.985f
            s.life -= 0.012f * st
            if (s.life <= 0f) { iter.remove(); continue }
            paint.color = s.color
            paint.alpha = al(Elements.FIREWORKS, (255 * s.life).toInt())
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f * u * (0.5f + s.life)
            paint.strokeCap = Paint.Cap.ROUND
            c.drawLine(s.x, s.y, s.x - s.vx * 2.5f, s.y - s.vy * 2.5f, paint)
            paint.style = Paint.Style.FILL
            paint.strokeCap = Paint.Cap.BUTT
            c.drawCircle(s.x, s.y, 5f * u * (0.4f + s.life), paint)
        }
    }
}
