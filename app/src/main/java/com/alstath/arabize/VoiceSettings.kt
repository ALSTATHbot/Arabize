package com.alstath.arabize

import android.content.Context
import android.content.SharedPreferences

data class SpeechLang(val label: String, val mlTag: String, val speechTag: String)

object VoiceSettings {
    private const val PREFS = "voice_prefs"

    val LANGUAGES = listOf(
        SpeechLang("الإنجليزية", "en", "en-US"),
        SpeechLang("العربية", "ar", "ar-SA"),
        SpeechLang("الفرنسية", "fr", "fr-FR"),
        SpeechLang("الإسبانية", "es", "es-ES"),
        SpeechLang("التركية", "tr", "tr-TR"),
        SpeechLang("الروسية", "ru", "ru-RU"),
        SpeechLang("الألمانية", "de", "de-DE"),
        SpeechLang("اليابانية", "ja", "ja-JP"),
        SpeechLang("الكورية", "ko", "ko-KR"),
        SpeechLang("الصينية", "zh", "zh-CN")
    )

    val TEXT_COLORS = listOf(
        "أبيض" to 0xFFFFFFFF.toInt(),
        "أصفر" to 0xFFFDE047.toInt(),
        "سماوي" to 0xFF67E8F9.toInt(),
        "أخضر" to 0xFF86EFAC.toInt()
    )

    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun sourceIndex(ctx: Context): Int = prefs(ctx).getInt("source", 0)
    fun targetIndex(ctx: Context): Int = prefs(ctx).getInt("target", 1)
    fun fontSp(ctx: Context): Int = prefs(ctx).getInt("font", 16)
    fun opacity(ctx: Context): Int = prefs(ctx).getInt("opacity", 85)
    fun colorIndex(ctx: Context): Int = prefs(ctx).getInt("color", 0)
    fun textColor(ctx: Context): Int = TEXT_COLORS[colorIndex(ctx)].second
    fun sourceSpeech(ctx: Context): String = LANGUAGES[sourceIndex(ctx)].speechTag
    fun sourceMl(ctx: Context): String = LANGUAGES[sourceIndex(ctx)].mlTag
    fun targetMl(ctx: Context): String = LANGUAGES[targetIndex(ctx)].mlTag

    fun set(ctx: Context, key: String, value: Int) {
        prefs(ctx).edit().putInt(key, value).apply()
    }

    // 0 = source and translation, 1 = translation only, 2 = source only
    fun displayMode(ctx: Context): Int = prefs(ctx).getInt("display", 0)

    // 0 = vertical (narrow panel), 1 = horizontal (wide panel)
    fun horizontal(ctx: Context): Boolean = prefs(ctx).getInt("orientation", 0) == 1

    // 0 = none, 1 = microphone, 2 = microphone and system audio (system audio is not available yet)
    fun audioSource(ctx: Context): Int = prefs(ctx).getInt("audio", 1)

    fun panelWidthDp(ctx: Context): Int = prefs(ctx).getInt("panel_w", 300)
    fun panelHeightDp(ctx: Context): Int = prefs(ctx).getInt("panel_h", 200)

    // 0 = off, 1 = speak each translation aloud
    fun speakEnabled(ctx: Context): Boolean = prefs(ctx).getInt("speak", 0) == 1
}
