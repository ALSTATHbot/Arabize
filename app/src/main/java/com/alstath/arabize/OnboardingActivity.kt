package com.alstath.arabize

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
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
    private lateinit var prevBtn: TextView
    private lateinit var dots: LinearLayout
    private val pages = mutableListOf<View>()

    private val slides = listOf(
        Triple(R.drawable.ic_logo, "مرحباً بك في Arabize", "منصة سهلة لتعريب ملفات الألعاب والتطبيقات إلى اللغة العربية."),
        Triple(R.drawable.ob_translate, "ترجمة ذكية للملفات", "اختر ملفات النصوص ودع التطبيق يساعدك في ترجمتها مع الحفاظ على المتغيرات والتنسيقات."),
        Triple(R.drawable.ob_rocket, "ابدأ تجربة التعريب", "أدوات بسيطة وتجربة منظمة لتعريب ملفاتك بسهولة.")
    )

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Show onboarding only once. Re-opening the app goes straight to Main.
        if (Theme.prefs(this).getBoolean(Theme.KEY_ONBOARDED, false)) {
            openMain()
            return
        }

        p = Theme.palette(this)
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg
        slides.forEach { (image, title, body) -> pages += buildPage(image, title, body) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            setPadding(0, dp(40), 0, dp(24))
        }

        root.addView(Ui.text(this, "تخطي", 14f, p.muted, bold = true).apply {
            gravity = Gravity.END
            setPadding(dp(20), dp(8), dp(20), 0)
            setOnClickListener { finishOnboarding() }
        })

        pager = ViewPager2(this).apply {
            adapter = PageAdapter()
            registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updateControls(position)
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

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), 0, dp(24), 0)
        }
        prevBtn = Ui.text(this, "السابق", 15f, p.muted, bold = true, center = true).apply {
            setOnClickListener { if (pager.currentItem > 0) pager.currentItem -= 1 }
        }
        nextBtn = Ui.button(this, p, "التالي") { next() }
        row.addView(prevBtn, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(nextBtn, LinearLayout.LayoutParams(0, -2, 2f).apply { marginStart = dp(12) })
        root.addView(row, LinearLayout.LayoutParams(-1, -2))

        setContentView(root)
        updateControls(0)
    }

    private fun buildPage(imageRes: Int, title: String, body: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(16), dp(28), dp(16))

            addView(
                ImageView(this@OnboardingActivity).apply {
                    setImageResource(imageRes)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    background = GradientDrawable().apply {
                        setColor(0xFFFFFFFF.toInt())
                        cornerRadius = dp(28).toFloat()
                    }
                    clipToOutline = true
                },
                LinearLayout.LayoutParams(dp(230), dp(230))
            )
            addView(Ui.text(this@OnboardingActivity, title, 22f, p.text, bold = true, center = true).apply {
                setPadding(0, dp(28), 0, dp(10))
            })
            addView(Ui.text(this@OnboardingActivity, body, 15f, p.muted, center = true))
        }

    private fun updateControls(position: Int) {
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
        prevBtn.visibility = if (position == 0) View.INVISIBLE else View.VISIBLE
        nextBtn.text = if (position == pages.size - 1) "ابدأ الآن" else "التالي"
    }

    private fun next() {
        if (pager.currentItem < pages.size - 1) pager.currentItem += 1 else finishOnboarding()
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
