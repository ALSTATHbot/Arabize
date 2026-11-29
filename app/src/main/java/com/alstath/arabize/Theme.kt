package com.alstath.arabize

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

class Palette(
    val bg: Int,
    val card: Int,
    val border: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val accent2: Int
)

object Theme {
    const val PREFS = "arabize_prefs"
    const val KEY_DARK = "dark_mode"
    const val KEY_ONBOARDED = "onboarded"

    private val DARK = Palette(
        bg = Color.parseColor("#0B0F1E"),
        card = Color.parseColor("#151B2E"),
        border = Color.parseColor("#26304A"),
        text = Color.parseColor("#F1F5FF"),
        muted = Color.parseColor("#8C97B5"),
        accent = Color.parseColor("#7C3AED"),
        accent2 = Color.parseColor("#2563EB")
    )

    private val LIGHT = Palette(
        bg = Color.parseColor("#F3F5FB"),
        card = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#E2E8F0"),
        text = Color.parseColor("#0F172A"),
        muted = Color.parseColor("#64748B"),
        accent = Color.parseColor("#7C3AED"),
        accent2 = Color.parseColor("#2563EB")
    )

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDark(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_DARK, true)

    fun setDark(ctx: Context, dark: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun palette(ctx: Context): Palette = if (isDark(ctx)) DARK else LIGHT

    fun gradient(p: Palette, radiusPx: Float): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(p.accent, p.accent2))
            .apply { cornerRadius = radiusPx }

    fun card(p: Palette, radiusPx: Float, strokePx: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(p.card)
            cornerRadius = radiusPx
            setStroke(strokePx, p.border)
        }
}
