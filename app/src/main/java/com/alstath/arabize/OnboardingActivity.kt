package com.alstath.arabize

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

class OnboardingActivity : Activity() {

    private lateinit var p: Palette
    private lateinit var pager: ViewPager2
    private lateinit var nextBtn: TextView
    private lateinit var dots: LinearLayout
    private val pages = mutableListOf<View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Theme.prefs(this).getBoolean(Theme.KEY_ONBOARDED, false)) {
            openMain()
            return
        }

        p = Theme.palette(this)
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg

        pages += buildPage(null, "مرحباً بك في معرّب ستوديو", "حوّل ألعابك وتطبيقاتك إلى العربية بذكاء واحترافية")
        pages += buildPage(Icons.GLOBE, "كشف اللغة تلقائياً", "نتعرف على لغة كل ملف ونترجمه إلى العربية مع الحفاظ على المتغيرات مثل %s و {0}")
        pages += buildPage(Icons.SHIELD, "آمن ومنظم", "تتم الترجمة على جهازك، وتُحفظ الملفات في مجلد Arabize داخل التنزيلات")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            setPadding(0, dp(40), 0, dp(24))
        }

        root.addView(Ui.text(this, "تخطي", 14f, p.muted).apply {
            gravity = Gravity.END
            setPadding(dp(20), dp(8), dp(20), 0)
            setOnClickListener { finishOnboarding() }
        })

        pager = ViewPager2(this).apply {
            adapter = PageAdapter()
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updateDots(position)
                }
            })
        }
        root.addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))

        dots = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(12))
        }
        root.addView(dots, LinearLayout.LayoutParams(-1, -2))

        nextBtn = Ui.button(this, p, "التالي") { next() }
        root.addView(nextBtn, LinearLayout.LayoutParams(-1, -2).apply {
            marginStart = dp(24)
            marginEnd = dp(24)
        })

        setContentView(root)
        updateDots(0)
    }

    private fun buildPage(glyph: String?, title: String, body: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))

            if (glyph == null) {
                addView(
                    ImageView(this@OnboardingActivity).apply { setImageResource(R.drawable.ic_logo) },
                    LinearLayout.LayoutParams(dp(180), dp(180))
                )
            } else {
                addView(
                    Ui.icon(this@OnboardingActivity, glyph, p.accent, 64f),
                    LinearLayout.LayoutParams(dp(180), dp(180))
                )
            }
            addView(Ui.text(this@OnboardingActivity, title, 22f, p.text, bold = true, center = true).apply {
                setPadding(0, dp(28), 0, dp(10))
            })
            addView(Ui.text(this@OnboardingActivity, body, 15f, p.muted, center = true))
        }

    private fun updateDots(position: Int) {
        dots.removeAllViews()
        pages.indices.forEach { i ->
            val dot = View(this).apply {
                setBackgroundColor(if (i == position) p.accent else p.border)
            }
            dots.addView(
                dot,
                LinearLayout.LayoutParams(if (i == position) dp(22) else dp(8), dp(8)).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                }
            )
        }
        nextBtn.text = if (position == pages.size - 1) "ابدأ الآن" else "التالي"
    }

    private fun next() {
        if (pager.currentItem < pages.size - 1) {
            pager.currentItem += 1
        } else {
            finishOnboarding()
        }
    }

    private fun finishOnboarding() {
        Theme.prefs(this).edit().putBoolean(Theme.KEY_ONBOARDED, true).apply()
        openMain()
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun dp(value: Int): Int = Ui.dp(this, value)

    private inner class PageAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = pages.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val frame = FrameLayout(this@OnboardingActivity).apply {
                layoutParams = ViewGroup.LayoutParams(-1, -1)
            }
            return object : RecyclerView.ViewHolder(frame) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val frame = holder.itemView as FrameLayout
            val page = pages[position]
            (page.parent as? ViewGroup)?.removeView(page)
            frame.removeAllViews()
            frame.addView(page)
        }
    }
}
