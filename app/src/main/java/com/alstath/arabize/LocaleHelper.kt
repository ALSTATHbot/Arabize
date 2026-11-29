package com.alstath.arabize

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleHelper {
    private const val KEY = "app_language"

    // Index 0 = follow the system. Existing indexes are kept so saved choices stay valid.
    val TAGS = listOf("", "ar", "en", "ckb", "fr", "es", "tr", "ru", "de", "ja", "ko", "zh")
    val NATIVE_NAMES = listOf(
        "", "العربية", "English", "کوردی", "Français", "Español",
        "Türkçe", "Русский", "Deutsch", "日本語", "한국어", "中文"
    )

    fun mode(ctx: Context): Int = Theme.prefs(ctx).getInt(KEY, 0)

    fun set(ctx: Context, value: Int) {
        Theme.prefs(ctx).edit().putInt(KEY, value).apply()
    }

    // Applies the chosen language and direction. Arabic and Kurdish are right-to-left.
    fun wrap(base: Context): Context {
        val tag = TAGS.getOrNull(mode(base))
        if (tag.isNullOrEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
