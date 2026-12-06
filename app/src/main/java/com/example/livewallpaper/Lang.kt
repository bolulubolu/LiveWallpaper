package com.example.livewallpaper

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** In-app language: default Traditional Chinese (Hong Kong); user can switch to English. */
object Lang {
    fun wrap(base: Context): Context {
        val loc = if (Prefs(base).lang == 1) Locale.ENGLISH else Locale("zh", "HK")
        Locale.setDefault(loc)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        return base.createConfigurationContext(cfg)
    }
}
