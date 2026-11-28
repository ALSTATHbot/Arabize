package com.alstath.arabize

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

// Font Awesome Free code points. Font files live in app/src/main/assets/.
object Icons {
    const val HOME = "\uf015"
    const val GEAR = "\uf013"
    const val INFO = "\uf05a"
    const val SUN = "\uf185"
    const val MOON = "\uf186"
    const val BARS = "\uf0c9"
    const val FOLDER = "\uf07c"
    const val GLOBE = "\uf0ac"
    const val ROCKET = "\uf135"
    const val GAMEPAD = "\uf11b"
    const val SHIELD = "\uf3ed"
    const val CHEVRON = "\uf053"
    const val WHATSAPP = "\uf232"
    const val TELEGRAM = "\uf2c6"
    const val YOUTUBE = "\uf167"
}

object Ui {

    fun dp(ctx: Context, value: Int): Int = (value * ctx.resources.displayMetrics.density).toInt()

    fun solidFont(ctx: Context): Typeface = load(ctx, "fa_solid.ttf")

    fun brandFont(ctx: Context): Typeface = load(ctx, "fa_brands.ttf")

    private fun load(ctx: Context, file: String): Typeface =
        try {
            Typeface.createFromAsset(ctx.assets, file)
        } catch (e: Exception) {
            Typeface.DEFAULT
        }

    fun column(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
    }

    fun text(
        ctx: Context,
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false,
        center: Boolean = false
    ): TextView = TextView(ctx).apply {
        text = value
        textSize = size
        setTextColor(color)
        setLineSpacing(0f, 1.25f)
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        if (center) gravity = Gravity.CENTER
        setPadding(0, dp(ctx, 2), 0, dp(ctx, 2))
    }

    fun icon(
        ctx: Context,
        glyph: String,
        color: Int,
        size: Float = 18f,
        brand: Boolean = false
    ): TextView = TextView(ctx).apply {
        text = glyph
        textSize = size
        setTextColor(color)
        typeface = if (brand) brandFont(ctx) else solidFont(ctx)
        gravity = Gravity.CENTER
    }

    fun card(ctx: Context, p: Palette): LinearLayout = column(ctx).apply {
        setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16))
        background = Theme.card(p, dp(ctx, 16).toFloat(), dp(ctx, 1))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ctx, 14) }
    }

    fun button(ctx: Context, p: Palette, label: String, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = label
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(ctx, 14), dp(ctx, 14), dp(ctx, 14), dp(ctx, 14))
            background = Theme.gradient(p, dp(ctx, 14).toFloat())
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ctx, 10) }
            setOnClickListener { onClick() }
        }

    fun actionRow(
        ctx: Context,
        p: Palette,
        glyph: String,
        brand: Boolean,
        label: String,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
        background = Theme.card(p, dp(ctx, 12).toFloat(), dp(ctx, 1))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ctx, 10) }
        addView(icon(ctx, glyph, p.accent, 18f, brand), LinearLayout.LayoutParams(dp(ctx, 30), -2))
        addView(text(ctx, label, 14f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        addView(icon(ctx, Icons.CHEVRON, p.muted, 14f), LinearLayout.LayoutParams(dp(ctx, 20), -2))
        setOnClickListener { onClick() }
    }
}
