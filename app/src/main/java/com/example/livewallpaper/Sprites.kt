package com.example.livewallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlin.math.max

/**
 * Optional open-source artwork. Put PNG/WebP files in app/src/main/assets/sprites/ named
 *   petal_*.png  leaf_*.png  snowflake_*.png  tree_*.png
 * Whatever is present is used; anything missing falls back to the built-in drawings.
 */
object Sprites {
    private val cache = HashMap<String, List<Bitmap>>()

    @Synchronized
    fun get(ctx: Context, kind: String): List<Bitmap> = cache.getOrPut(kind) { load(ctx.applicationContext, kind) }

    private fun load(ctx: Context, kind: String): List<Bitmap> {
        val out = ArrayList<Bitmap>()
        val names: Array<String> = try { ctx.assets.list("sprites") ?: emptyArray() } catch (e: Exception) { emptyArray() }
        for (n in names.sorted()) {
            val low = n.lowercase()
            if (!low.startsWith(kind + "_") || !(low.endsWith(".png") || low.endsWith(".webp"))) continue
            try {
                ctx.assets.open("sprites/$n").use { BitmapFactory.decodeStream(it) }?.let { out.add(shrink(it)) }
            } catch (e: Exception) { }
        }
        return out
    }

    private fun shrink(b: Bitmap): Bitmap {
        val m = max(b.width, b.height)
        if (m <= 256) return b
        val s = 256f / m
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }
}
