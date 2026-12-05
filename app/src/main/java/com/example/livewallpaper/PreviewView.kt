package com.example.livewallpaper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider

/** Live, rounded preview that runs the same renderer as the real wallpaper. */
class PreviewView(ctx: Context) : View(ctx) {
    private val r = Renderer(ctx.applicationContext)
    private var profile = Profile()
    private var saver = false

    init {
        val rad = 22f * ctx.resources.displayMetrics.density
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, rad) }
        }
        clipToOutline = true
    }

    fun setProfile(p: Profile, powerSave: Boolean) {
        profile = p
        saver = powerSave
        if (width > 0) r.configure(p, width, height, powerSave)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        r.configure(profile, w, h, saver)
    }

    override fun onDraw(canvas: Canvas) {
        r.draw(canvas)
        postInvalidateDelayed(r.frameDelay)
    }
}
