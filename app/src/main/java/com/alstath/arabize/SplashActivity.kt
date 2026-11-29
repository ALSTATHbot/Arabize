package com.alstath.arabize

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar

class SplashActivity : Activity() {

    companion object {
        private const val DURATION_MS = 3000L
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = Theme.palette(this)
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_logo)
            alpha = 0f
            scaleX = 0.7f
            scaleY = 0.7f
        }
        val bar = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(p.accent)
        }

        val root = Ui.column(this).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(p.bg)
            addView(logo, LinearLayout.LayoutParams(Ui.dp(this@SplashActivity, 140), Ui.dp(this@SplashActivity, 140)))
            addView(ImageView(this@SplashActivity).apply { setImageResource(R.drawable.splash_rocket) }, LinearLayout.LayoutParams(Ui.dp(this@SplashActivity, 150), Ui.dp(this@SplashActivity, 150)))
            addView(Ui.text(this@SplashActivity, "Arabize Studio", 26f, p.text, bold = true, center = true).apply {
                setPadding(0, Ui.dp(this@SplashActivity, 18), 0, 0)
            })
            addView(Ui.text(this@SplashActivity, "Game Localization", 13f, p.muted, center = true))
            addView(
                bar,
                LinearLayout.LayoutParams(Ui.dp(this@SplashActivity, 32), Ui.dp(this@SplashActivity, 32)).apply {
                    topMargin = Ui.dp(this@SplashActivity, 36)
                }
            )
            addView(Ui.text(this@SplashActivity, "جارٍ التحميل...", 13f, p.muted, center = true).apply {
                setPadding(0, Ui.dp(this@SplashActivity, 10), 0, 0)
            })
        }
        setContentView(root)
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900).start()
        handler.postDelayed({ goNext() }, DURATION_MS)
    }

    private fun goNext() {
        val target = if (Theme.prefs(this).getBoolean(Theme.KEY_ONBOARDED, false)) {
            MainActivity::class.java
        } else {
            OnboardingActivity::class.java
        }
        startActivity(Intent(this, target))
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
