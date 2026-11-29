package com.alstath.arabize

import android.content.Context
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Every icon is a local Android vector drawable (res/drawable/ic_*.xml).
// No fonts, no network, no Unicode glyphs.
object Icons {
    val HOME = R.drawable.ic_home
    val GEAR = R.drawable.ic_settings
    val INFO = R.drawable.ic_info
    val SUN = R.drawable.ic_sun
    val MOON = R.drawable.ic_moon
    val BARS = R.drawable.ic_menu
    val CLOSE = R.drawable.ic_close
    val FOLDER = R.drawable.ic_folder
    val GLOBE = R.drawable.ic_globe
    val ROCKET = R.drawable.ic_play
    val GAMEPAD = R.drawable.ic_apps
    val SHIELD = R.drawable.ic_shield
    val CHEVRON = R.drawable.ic_chevron_left
    val LINK = R.drawable.ic_link
    val HISTORY = R.drawable.ic_history
    val MAIL = R.drawable.ic_mail
    val HELP = R.drawable.ic_help
    val MIC = R.drawable.ic_mic
    val BACK = R.drawable.ic_back
    // Brand logos are not in the Material set; generic link icon until official brand SVGs are added.
    val WHATSAPP = LINK
    val TELEGRAM = LINK
    val YOUTUBE = LINK
}

object Ui {

    fun dp(ctx: Context, value: Int): Int = (value * ctx.resources.displayMetrics.density).toInt()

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

    fun icon(ctx: Context, res: Int, color: Int, size: Float = 18f): ImageView = ImageView(ctx).apply {
        setImageResource(res)
        setColorFilter(color, PorterDuff.Mode.SRC_IN)
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = LinearLayout.LayoutParams(dp(ctx, size.toInt()), dp(ctx, size.toInt()))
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

    // `brand` is kept for call-site compatibility; brand logos currently use the link icon.
    fun actionRow(
        ctx: Context,
        p: Palette,
        glyph: Int,
        brand: Boolean,
        label: String,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
        background = Theme.card(p, dp(ctx, 12).toFloat(), dp(ctx, 1))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(ctx, 10) }
        addView(icon(ctx, glyph, p.accent, 20f), LinearLayout.LayoutParams(dp(ctx, 30), dp(ctx, 30)))
        addView(text(ctx, label, 14f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        addView(icon(ctx, Icons.CHEVRON, p.muted, 16f), LinearLayout.LayoutParams(dp(ctx, 20), dp(ctx, 20)))
        setOnClickListener { onClick() }
    }
}
