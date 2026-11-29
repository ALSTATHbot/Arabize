package com.alstath.arabize

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleHelper {
    private const val KEY = "app_language"
    const val SYSTEM = 0
    const val ARABIC = 1
    const val ENGLISH = 2
    const val KURDISH = 3

    fun mode(ctx: Context): Int = Theme.prefs(ctx).getInt(KEY, SYSTEM)

    fun set(ctx: Context, value: Int) {
        Theme.prefs(ctx).edit().putInt(KEY, value).apply()
    }

    // Applies the chosen language and direction: RTL for Arabic and Kurdish, LTR for English.
    fun wrap(base: Context): Context {
        val tag = when (mode(base)) {
            ARABIC -> "ar"
            ENGLISH -> "en"
            KURDISH -> "ckb"
            else -> return base
        }
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
