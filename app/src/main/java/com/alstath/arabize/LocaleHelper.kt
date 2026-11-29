package com.alstath.arabize

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleHelper {
    private const val KEY = "app_language"
    const val SYSTEM = 0
    const val ARABIC = 1
    const val ENGLISH = 2

    fun mode(ctx: Context): Int = Theme.prefs(ctx).getInt(KEY, SYSTEM)

    fun set(ctx: Context, value: Int) {
        Theme.prefs(ctx).edit().putInt(KEY, value).apply()
    }

    // Wraps the base context with the chosen locale. Direction follows the language (RTL for Arabic, LTR for English).
    fun wrap(base: Context): Context {
        val m = mode(base)
        if (m == SYSTEM) return base
        val locale = if (m == ARABIC) Locale.forLanguageTag("ar") else Locale.forLanguageTag("en")
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
