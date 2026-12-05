package com.example.livewallpaper

import android.app.WallpaperManager
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Canvas
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

class AnimatedWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = WallpaperEngine()

    inner class WallpaperEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val renderer = Renderer(applicationContext)
        private lateinit var prefs: Prefs
        private var visible = false
        private var sw = 0
        private var sh = 0
        private var tick = 0
        private var saverOn = false
        private val frame = Runnable { drawFrame() }
        private val reload = Runnable { applyConfig() }
        private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            handler.removeCallbacks(reload)
            handler.postDelayed(reload, 150)
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            prefs = Prefs(applicationContext)
            prefs.sp.registerOnSharedPreferenceChangeListener(listener)
        }

        override fun onDestroy() {
            prefs.sp.unregisterOnSharedPreferenceChangeListener(listener)
            handler.removeCallbacksAndMessages(null)
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            sw = width; sh = height
            applyConfig()
            super.onSurfaceChanged(holder, format, width, height)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) { applyConfig(); handler.removeCallbacks(frame); handler.post(frame) }
            else handler.removeCallbacks(frame)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        /** Which screen is this engine drawing? (Android 14+ on devices that allow separate live wallpapers.) */
        private fun isLock(): Boolean = try {
            val f = Engine::class.java.getMethod("getWallpaperFlags").invoke(this) as Int
            (f and WallpaperManager.FLAG_LOCK) != 0 && (f and WallpaperManager.FLAG_SYSTEM) == 0
        } catch (e: Throwable) { false }

        private fun computeSaver(): Boolean = when (prefs.powerMode) {
            1 -> true
            2 -> {
                val bi = applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                val status = bi?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                val pct = if (level >= 0 && scale > 0) level * 100 / scale else 100
                val pm = getSystemService(PowerManager::class.java)
                (!charging && pct <= prefs.batteryLimit) || (pm?.isPowerSaveMode == true)
            }
            else -> false
        }

        private fun applyConfig() {
            if (sw <= 0 || sh <= 0) return
            prefs.scheduleTick()
            saverOn = computeSaver()
            val key = if (prefs.separate && isLock()) "lock" else "home"
            renderer.configure(prefs.profile(key), sw, sh, saverOn)
        }

        private fun drawFrame() {
            if (!visible) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = if (Build.VERSION.SDK_INT >= 26) holder.lockHardwareCanvas() else holder.lockCanvas()
                if (canvas != null) renderer.draw(canvas)
            } catch (e: Exception) {
            } finally {
                if (canvas != null) try { holder.unlockCanvasAndPost(canvas) } catch (e: Exception) {}
            }
            // about once a minute: re-check battery / schedule
            tick++
            if (tick % 1200 == 0) {
                if (computeSaver() != saverOn || prefs.scheduleHours > 0) applyConfig()
            }
            handler.removeCallbacks(frame)
            handler.postDelayed(frame, renderer.frameDelay)
        }
    }
}
