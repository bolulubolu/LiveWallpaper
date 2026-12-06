package com.example.livewallpaper

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager

/** One place that decides whether power saving is active (used by the wallpaper AND the in-app preview). */
object Power {
    class State(val saver: Boolean, val pct: Int)

    fun state(ctx: Context, prefs: Prefs): State {
        val bi = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = bi?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 100
        val sys = ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        val saver = when (prefs.powerMode) {
            1 -> true
            2 -> (!charging && pct <= prefs.batteryLimit) || sys
            else -> false
        }
        return State(saver, pct)
    }
}
