package com.example.livewallpaper

import android.content.Context
import android.content.SharedPreferences

/** Per-element settings. color 0 = element's own default colours; alpha is a percentage. */
data class ElementCfg(
    val amount: Int = 50,   // 0..100
    val speed: Int = 50,    // 10..100
    val color: Int = 0,
    val alpha: Int = 100    // 10..100
)

data class Profile(
    val bg: Int = 0,          // 0..99, or -1 = user photo
    val hue: Int = 0,         // 0..360 colour tone shift
    val elements: Int = Elements.recommended(0),
    val cfg: List<ElementCfg> = List(Elements.COUNT) { ElementCfg() }
)

object Elements {
    const val HEARTS = 0
    const val BUBBLES = 1
    const val FOG = 2
    const val SPARKLES = 3
    const val FIREWORKS = 4
    const val SNOW = 5
    const val PETALS = 6
    const val FIREFLIES = 7
    const val METEORS = 8
    const val BUTTERFLIES = 9
    const val COUNT = 10
    val MAX = intArrayOf(30, 40, 6, 60, 0, 120, 40, 30, 0, 12)

    /** 0 = automatic (the element's own colours) */
    val COLORS = intArrayOf(
        0, 0xFFFFFFFF.toInt(), 0xFFFF6FA5.toInt(), 0xFFFF5252.toInt(), 0xFFFF9800.toInt(),
        0xFFFFEB3B.toInt(), 0xFF69F0AE.toInt(), 0xFF40C4FF.toInt(), 0xFFB388FF.toInt()
    )

    fun bit(i: Int) = 1 shl i
    fun has(mask: Int, i: Int) = (mask and (1 shl i)) != 0

    /** Recommended animation for a background (style = index / 10). */
    fun recommended(index: Int): Int {
        if (index < 0) return bit(SPARKLES)
        val v = index % 10
        return when (index / 10) {
            0 -> bit(HEARTS) or bit(SPARKLES)
            1 -> bit(BUBBLES) or bit(SPARKLES)
            2 -> when (v) {
                8 -> bit(FOG) or bit(FIREFLIES)          // sunset
                9 -> bit(FIREFLIES) or bit(SPARKLES)     // afterglow
                else -> bit(FOG) or bit(BUTTERFLIES)
            }
            3 -> when (v) {
                0, 1 -> bit(PETALS) or bit(BUTTERFLIES)
                2, 3, 4 -> bit(BUBBLES) or bit(SPARKLES)
                5, 6, 7 -> bit(PETALS) or bit(FOG)
                else -> bit(SNOW) or bit(SPARKLES)
            }
            4 -> bit(BUBBLES) or bit(FOG)
            5 -> bit(SPARKLES) or bit(FIREWORKS)
            6 -> bit(SPARKLES) or bit(METEORS)
            7 -> bit(BUBBLES) or bit(FOG)
            8 -> bit(PETALS) or bit(BUTTERFLIES)
            else -> bit(BUTTERFLIES) or bit(PETALS)
        }
    }
}

class Prefs(c: Context) {
    val sp: SharedPreferences = (c.applicationContext ?: c).getSharedPreferences("wp2", Context.MODE_PRIVATE)

    var lang: Int               // 0 = Traditional Chinese (HK, default), 1 = English
        get() = sp.getInt("lang", 0)
        set(v) { sp.edit().putInt("lang", v).apply() }
    var simple: Boolean
        get() = sp.getBoolean("simple", true)
        set(v) { sp.edit().putBoolean("simple", v).apply() }
    var accent: Int
        get() = sp.getInt("accent", 0).coerceIn(0, ACCENTS.lastIndex)
        set(v) { sp.edit().putInt("accent", v).apply() }
    var separate: Boolean
        get() = sp.getBoolean("separate", false)
        set(v) { sp.edit().putBoolean("separate", v).apply() }
    var autoMatch: Boolean
        get() = sp.getBoolean("autoMatch", true)
        set(v) { sp.edit().putBoolean("autoMatch", v).apply() }
    var powerMode: Int          // 0 off, 1 on, 2 auto
        get() = sp.getInt("powerMode", 2)
        set(v) { sp.edit().putInt("powerMode", v).apply() }
    var batteryLimit: Int
        get() = sp.getInt("batteryLimit", 20)
        set(v) { sp.edit().putInt("batteryLimit", v).apply() }
    var scheduleHours: Int      // 0 = off
        get() = sp.getInt("scheduleHours", 0)
        set(v) { sp.edit().putInt("scheduleHours", v).apply() }
    var favOnly: Boolean
        get() = sp.getBoolean("favOnly", false)
        set(v) { sp.edit().putBoolean("favOnly", v).apply() }

    fun key(edit: String) = if (separate) edit else "home"

    fun profile(key: String) = Profile(
        sp.getInt("${key}_bg", 0),
        sp.getInt("${key}_hue", 0),
        sp.getInt("${key}_el", Elements.recommended(0)),
        List(Elements.COUNT) { i ->
            ElementCfg(
                sp.getInt("${key}_e${i}a", 50), sp.getInt("${key}_e${i}s", 50),
                sp.getInt("${key}_e${i}c", 0), sp.getInt("${key}_e${i}o", 100)
            )
        }
    )

    fun update(key: String, f: (Profile) -> Profile) {
        val p = f(profile(key))
        val e = sp.edit().putInt("${key}_bg", p.bg).putInt("${key}_hue", p.hue).putInt("${key}_el", p.elements)
        p.cfg.forEachIndexed { i, c ->
            e.putInt("${key}_e${i}a", c.amount).putInt("${key}_e${i}s", c.speed)
                .putInt("${key}_e${i}c", c.color).putInt("${key}_e${i}o", c.alpha)
        }
        e.apply()
    }

    fun favs(): Set<String> = sp.getStringSet("fav", emptySet()) ?: emptySet()
    fun isFav(i: Int) = favs().contains(i.toString())
    fun toggleFav(i: Int) {
        val s = favs().toMutableSet()
        if (!s.add(i.toString())) s.remove(i.toString())
        sp.edit().putStringSet("fav", s).apply()
    }

    fun touchPhoto() { sp.edit().putLong("photoVer", System.currentTimeMillis()).apply() }
    fun resetSchedule() { sp.edit().putLong("lastChange", 0L).apply() }

    /** Called by the wallpaper service: rotates the background when the interval has passed. */
    fun scheduleTick() {
        val hrs = scheduleHours
        if (hrs <= 0) return
        val now = System.currentTimeMillis()
        val last = sp.getLong("lastChange", 0L)
        if (last == 0L) { sp.edit().putLong("lastChange", now).apply(); return }
        if (now - last < hrs * 3_600_000L) return
        val favList = favs().mapNotNull { it.toIntOrNull() }
        val pool = if (favOnly && favList.isNotEmpty()) favList else (0 until Backgrounds.TOTAL).toList()
        val keys = if (separate) listOf("home", "lock") else listOf("home")
        for (k in keys) {
            val cur = profile(k).bg
            val next = pool.filter { it != cur }.randomOrNull() ?: cur
            update(k) { it.copy(bg = next, elements = if (autoMatch) Elements.recommended(next) else it.elements) }
        }
        sp.edit().putLong("lastChange", now).apply()
    }

    companion object {
        val ACCENTS = intArrayOf(
            0xFF7E57C2.toInt(), 0xFFD81B60.toInt(), 0xFF1565C0.toInt(),
            0xFF2E7D32.toInt(), 0xFFE65100.toInt(), 0xFF00796B.toInt()
        )
    }
}
