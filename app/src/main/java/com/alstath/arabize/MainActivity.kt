package com.alstath.arabize

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.EditText
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.SeekBar
import android.provider.Settings
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage

class MainActivity : Activity() {

    companion object {
        private const val REQUEST_PICK = 1
        private const val REQUEST_ATTACH = 2
        private const val REQUEST_AUDIO = 3
        private const val LANGUAGE_SAMPLE = 30
        private const val OUTPUT_FOLDER = "Arabize"
        private const val VERSION = "4.0.0"
        private const val KEY_SCREEN = "screen"
    }

    private lateinit var p: Palette
    private lateinit var drawer: DrawerLayout
    private lateinit var titleView: TextView
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var startBtn: TextView
    private lateinit var appsList: LinearLayout
    private lateinit var historyList: LinearLayout

    private val navRows = mutableMapOf<String, LinearLayout>()
    private val screens = mutableMapOf<String, View>()
    private val selectedFiles = mutableListOf<Uri>()
    private var currentScreen = "home"
    private val backStack = mutableListOf<String>()
    private lateinit var header: ViewGroup
    private lateinit var backBtn: View
    private var attachmentUri: Uri? = null
    private var attachLabel: TextView? = null
    private lateinit var voiceStatus: TextView
    private lateinit var voiceButton: TextView

    private val navItems by lazy { listOf(
        Triple("home", getString(R.string.nav_home), Icons.HOME),
        Triple("apps", getString(R.string.nav_apps), Icons.GAMEPAD),
        Triple("settings", getString(R.string.nav_settings), Icons.GEAR),
        Triple("voice", getString(R.string.nav_voice), Icons.MIC),
        Triple("about", getString(R.string.nav_about), Icons.INFO),
        Triple("history", getString(R.string.nav_history), Icons.HISTORY),
        Triple("help", getString(R.string.nav_help), Icons.HELP),
        Triple("contact", getString(R.string.nav_contact), Icons.MAIL)
    ) }

    // ---------- Lifecycle ----------

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = Theme.palette(this)
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg

        val content = Ui.column(this@MainActivity).apply { setBackgroundColor(p.bg) }
        header = buildHeader() as ViewGroup
        content.addView(header)
        backBtn = iconButton(Icons.BACK) { goBack() }.apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(dp(40), dp(40), Gravity.LEFT or Gravity.CENTER_VERTICAL)
        }
        header.addView(backBtn)

        val frame = FrameLayout(this)
        screens["home"] = buildHome()
        screens["apps"] = buildApps()
        screens["settings"] = buildSettings()
        screens["about"] = buildAbout()
        screens["history"] = buildHistory()
        screens["help"] = buildHelp()
        screens["voice"] = buildVoice()
        screens["models"] = buildModels()
        screens["contact"] = buildContact()
        screens.values.forEach { frame.addView(it) }
        content.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        content.addView(buildBottomNav())

        drawer = DrawerLayout(this)
        drawer.addView(content, DrawerLayout.LayoutParams(-1, -1))
        drawer.addView(
            ScrollView(this).apply { setBackgroundColor(p.card); addView(buildDrawer()) },
            DrawerLayout.LayoutParams(dp(290), -1).apply { gravity = Gravity.START }
        )
        setContentView(drawer)
        show(savedInstanceState?.getString(KEY_SCREEN) ?: "home")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SCREEN, currentScreen)
    }

    private fun show(id: String, remember: Boolean = true) {
        if (remember && id != currentScreen) backStack.add(currentScreen)
        currentScreen = id
        header.getChildAt(0).visibility = if (id == "home") View.VISIBLE else View.GONE
        backBtn.visibility = if (id == "home") View.GONE else View.VISIBLE
        screens.forEach { (key, view) ->
            view.visibility = if (key == id) View.VISIBLE else View.GONE
        }
        navRows.forEach { (key, row) ->
            val selected = key == id
            row.background = if (selected) Theme.gradient(p, dp(14).toFloat()) else null
            for (i in 0 until row.childCount) {
                val child = row.getChildAt(i); val c = if (selected) 0xFFFFFFFF.toInt() else p.text; if (child is TextView) child.setTextColor(c) else if (child is ImageView) child.setColorFilter(c, android.graphics.PorterDuff.Mode.SRC_IN)
            }
        }
        syncBottomNav(id)
        if (id == "apps") refreshApps()
        if (id == "history") refreshHistory()
        if (id == "voice") refreshVoice(VoiceService.running)
        if (id == "models") refreshModels()
    }

    // ---------- Header & drawer ----------

    private fun buildHeader(): View = FrameLayout(this).apply {
        setBackgroundColor(p.card)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        addView(
            iconButton(if (Theme.isDark(this@MainActivity)) Icons.SUN else Icons.MOON) {
                Theme.setDark(this@MainActivity, !Theme.isDark(this@MainActivity))
                recreate()
            },
            FrameLayout.LayoutParams(dp(40), dp(40), Gravity.LEFT or Gravity.CENTER_VERTICAL)
        )
        addView(
            LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_logo) },
                    LinearLayout.LayoutParams(dp(26), dp(26))
                )
                addView(
                    txt("Arabize Studio", 16f, p.text, bold = true),
                    LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) }
                )
            },
            FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)
        )
        addView(
            iconButton(Icons.BARS) { drawer.openDrawer(Gravity.START) },
            FrameLayout.LayoutParams(dp(40), dp(40), Gravity.RIGHT or Gravity.CENTER_VERTICAL)
        )
    }

    // Bottom navigation: Home, Support, About
    private val bottomItems by lazy { listOf(
        Triple("home", getString(R.string.nav_home), Icons.HOME),
        Triple("apps", getString(R.string.nav_apps), Icons.GAMEPAD),
        Triple("help", getString(R.string.nav_support), Icons.HELP)
    ) }
    private val bottomTabs = mutableMapOf<String, LinearLayout>()

    private fun buildBottomNav(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setBackgroundColor(p.card)
        setPadding(dp(6), dp(6), dp(6), dp(6))
        bottomItems.forEach { (id, label, glyph) ->
            val tab = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(6))
                addView(Ui.icon(this@MainActivity, glyph, p.muted, 20f))
                addView(txt(label, 11f, p.muted, center = true))
                setOnClickListener { show(id) }
            }
            bottomTabs[id] = tab
            addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun syncBottomNav(id: String) {
        bottomTabs.forEach { (key, tab) ->
            val color = if (key == id) p.accent else p.muted
            for (i in 0 until tab.childCount) {
                val child = tab.getChildAt(i)
                if (child is TextView) {
                    child.setTextColor(color)
                } else if (child is ImageView) {
                    child.setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN)
                }
            }
        }
    }

    private fun requestUninstall() {
        AlertDialog.Builder(this)
            .setTitle("إلغاء تثبيت التطبيق")
            .setMessage("سيفتح النظام نافذة الإزالة الرسمية. الملفات المحفوظة في Downloads لن تُحذف.")
            .setPositiveButton("متابعة") { _, _ ->
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun buildDrawer(): View = Ui.column(this@MainActivity).apply {
        setBackgroundColor(p.card)
        setPadding(dp(20), dp(48), dp(20), dp(24))
        addView(
            iconButton(Icons.CLOSE) { drawer.closeDrawers() },
            LinearLayout.LayoutParams(dp(42), dp(42)).apply { gravity = Gravity.END }
        )

        addView(
            ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_logo) },
            LinearLayout.LayoutParams(dp(96), dp(96)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        )
        addView(txt("معرّب ستوديو", 20f, p.text, bold = true, center = true))
        addView(txt("Arabize Studio · v$VERSION", 12f, p.muted, center = true))
        addView(
            View(this@MainActivity).apply { setBackgroundColor(p.border) },
            LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(20); bottomMargin = dp(12) }
        )
        navItems.forEach { (id, label, glyph) -> addView(navRow(id, label, glyph)) }
        addView(txt("© ALSTATH DEVELOPER", 11f, p.muted, center = true).apply { setPadding(0, dp(24), 0, 0) })
    }

    private fun navRow(id: String, label: String, glyph: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            addView(Ui.icon(this@MainActivity, glyph, p.text, 16f), LinearLayout.LayoutParams(dp(30), -2))
            addView(txt(label, 15f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
            setOnClickListener {
                show(id)
                drawer.closeDrawers()
            }
        }
        navRows[id] = row
        return row
    }

    // ---------- Screens ----------

    private fun buildHome(): View {
        val content = Ui.column(this@MainActivity)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Theme.gradient(p, dp(20).toFloat())
            setPadding(dp(18), dp(16), dp(10), dp(16))
            addView(
                Ui.column(this@MainActivity).apply {
                    addView(txt("تعريب الألعاب بذكاء", 18f, 0xFFFFFFFF.toInt(), bold = true))
                    addView(txt("اختر طريقة التعريب المناسبة لك", 12f, 0xE6FFFFFF.toInt()))
                },
                LinearLayout.LayoutParams(0, -2, 1f)
            )
            addView(
                ImageView(this@MainActivity).apply { setImageResource(R.drawable.home_vr) },
                LinearLayout.LayoutParams(dp(104), dp(104))
            )
        }
        content.addView(hero, LinearLayout.LayoutParams(-1, -2))

        content.addView(optionCard(Icons.FOLDER, "تعريب ملف", "اختر ملف strings.xml أو JSON أو .properties، وبعد الانتهاء يُحفظ الملف المعرّب في Downloads/Arabize.", null).apply {
            addView(Ui.button(this@MainActivity, p, "اختيار الملف") { pickFiles() })
            statusText = txt("لم يتم اختيار ملف", 13f, p.muted)
            addView(statusText)
            startBtn = Ui.button(this@MainActivity, p, "ابدأ التعريب") { startLocalization() }
            addView(startBtn)
            progress = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
            addView(progress, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(12) })
        })
        content.addView(optionCard(Icons.GLOBE, "تعريب صوتي", "يستمع التطبيق إلى الصوت ويترجمه فوق التطبيقات الأخرى في نافذة شفافة قابلة للتخصيص.", null).apply {
            addView(Ui.button(this@MainActivity, p, "فتح التعريب الصوتي") { show("voice") })
        })
        content.addView(optionCard(Icons.GAMEPAD, "تعريب لعبة أو برنامج", "رفع اللعبة واستخراج ملفاتها للتعريب التلقائي.", "قريباً"))

        content.addView(card().apply {
            addView(txt("السجل", 15f, p.accent, bold = true))
            logText = txt("جاهز.", 12f, p.muted)
            logText.typeface = Typeface.MONOSPACE
            addView(logText)
        })
        return scroll(content)
    }

    private fun buildApps(): View {
        val content = Ui.column(this@MainActivity)
        content.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.apps_gamer)
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(p.card)
                    cornerRadius = dp(18).toFloat()
                }
                clipToOutline = true
            },
            LinearLayout.LayoutParams(-1, dp(170))
        )
        content.addView(txt("التطبيقات المثبتة", 16f, p.text, bold = true))
        content.addView(txt("اختر تطبيقاً لعرض معلوماته. لتعريبه، استخرج ملف النصوص من مشروعه وارفعه من الرئيسية.", 13f, p.muted))
        appsList = Ui.column(this@MainActivity)
        content.addView(appsList, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        return scroll(content)
    }

    private fun refreshApps() {
        appsList.removeAllViews()
        val pm = packageManager
        val apps = pm.getInstalledApplications(0)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
        if (apps.isEmpty()) {
            appsList.addView(txt("لا توجد تطبيقات مثبتة من المستخدم", 13f, p.muted))
        }
        apps.take(200).forEach { appsList.addView(appRow(it)) }
    }

    private fun appRow(info: ApplicationInfo): LinearLayout {
        val label = packageManager.getApplicationLabel(info).toString()
        val row = Ui.card(this@MainActivity, p).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            ImageView(this).apply { setImageDrawable(packageManager.getApplicationIcon(info)) },
            LinearLayout.LayoutParams(dp(40), dp(40))
        )
        val texts = Ui.column(this@MainActivity).apply { setPadding(dp(12), 0, 0, 0) }
        texts.addView(txt(label, 14f, p.text, bold = true))
        texts.addView(txt(info.packageName, 11f, p.muted))
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        row.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(label)
                .setMessage("الحزمة: ${info.packageName}\n\nلتعريب هذا التطبيق، استخرج ملف النصوص (strings.xml) من مشروعه ثم ارفعه من الرئيسية.")
                .setPositiveButton("حسناً", null)
                .show()
        }
        return row
    }

    private fun buildSettings(): View {
        val content = Ui.column(this@MainActivity)

        content.addView(card().apply {
            addView(txt("المظهر", 15f, p.accent, bold = true))
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(txt("الوضع الداكن", 15f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(Switch(this@MainActivity).apply {
                isChecked = Theme.isDark(this@MainActivity)
                setOnCheckedChangeListener { _, checked ->
                    if (checked != Theme.isDark(this@MainActivity)) {
                        Theme.setDark(this@MainActivity, checked)
                        recreate()
                    }
                }
            })
            addView(row)
        })

        content.addView(card().apply {
            addView(txt("التخزين والبيانات", 15f, p.accent, bold = true))
            addView(txt("الملفات المترجمة تُحفظ في Downloads/$OUTPUT_FOLDER", 13f, p.muted))
            addView(Ui.button(this@MainActivity, p, "مسح السجل") {
                logText.text = ""
                toast("تم مسح السجل")
            })
        })

        content.addView(card().apply {
            addView(txt("إدارة التطبيق", 15f, p.accent, bold = true))
            addView(Ui.button(this@MainActivity, p, "إعدادات التعريب الصوتي") { show("voice") })
            addView(Ui.button(this@MainActivity, p, "التحقق من التحديثات") { openStoreForUpdate() })
            addView(Ui.button(this@MainActivity, p, "إلغاء تثبيت التطبيق") { requestUninstall() })
        })
        content.addView(card().apply {
            addView(txt("معلومات", 15f, p.accent, bold = true))
            addView(txt("الإصدار $VERSION", 13f, p.muted))
            addView(txt("اللغات المدعومة تُكتشف تلقائياً عبر ML Kit", 13f, p.muted))
        })

        content.addView(card().apply {
            addView(txt(getString(R.string.settings_language), 15f, p.accent, bold = true))
            val labels = arrayOf(getString(R.string.lang_system)) + LocaleHelper.NATIVE_NAMES.drop(1).toTypedArray()
            addView(Ui.button(this@MainActivity, p, labels[LocaleHelper.mode(this@MainActivity)]) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getString(R.string.settings_language))
                    .setSingleChoiceItems(labels, LocaleHelper.mode(this@MainActivity)) { dialog, which ->
                        LocaleHelper.set(this@MainActivity, which)
                        dialog.dismiss()
                        recreate()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            })
        })
        return scroll(content)
    }

    private fun buildAbout(): View {
        val content = Ui.column(this@MainActivity)
        content.addView(
            ImageView(this).apply { setImageResource(R.drawable.ic_logo) },
            LinearLayout.LayoutParams(dp(96), dp(96)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8) }
        )
        content.addView(txt("Arabize Studio", 22f, p.text, bold = true, center = true))
        content.addView(txt("الإصدار $VERSION", 12f, p.muted, center = true))

        content.addView(txt("تواصل معنا", 15f, p.accent, bold = true).apply { setPadding(0, dp(18), 0, dp(6)) })
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(socialButton(R.drawable.soc_whatsapp, "واتساب", 0x2225D366) { openUrl("https://wa.me/9647721615070") })
            addView(socialButton(R.drawable.soc_telegram, "تيليغرام", 0x22229ED9) { openUrl("https://t.me/ALSTATH") })
            addView(socialButton(R.drawable.soc_youtube, "YouTube", 0x22FF0000) { openUrl("https://www.youtube.com/@ALSTATH") })
            addView(socialButton(R.drawable.soc_instagram, "Instagram", 0x22E1306C) { openUrl("https://www.instagram.com/e18c") })
        })

        listOf(
            "عن التطبيق" to "Arabize Studio أداة احترافية لتعريب ملفات الألعاب والتطبيقات إلى العربية. تكشف لغة الملفات تلقائياً، وتترجمها على جهازك، وتحافظ على المتغيرات والتنسيق، ثم تحفظ النتيجة جاهزة للاستخدام.",
            "المميزات" to "• تعريب ملفات strings.xml وJSON وproperties.\n• ترجمة صوتية مباشرة فوق التطبيقات، مع تخصيص الشفافية والخط واللون والاتجاه.\n• سجل عمليات محفوظ ومرتب.\n• وضع داكن وفاتح، وواجهة بثلاث لغات.\n• إرسال الرسائل مع المرفقات عبر البريد.",
            "الخصوصية والأمان" to "• الترجمة تتم على جهازك بعد تنزيل النموذج مرة واحدة.\n• لا يجمع التطبيق IMEI أو الرقم التسلسلي.\n• معلومات الجهاز تُرفق فقط بموافقتك وبعد مراجعتها.\n• يطلب التطبيق كل إذن عند الحاجة فقط، ويشرح سببه.",
            "المطوّر" to "ALSTATH DEVELOPER\nللدعم والاستفسارات: alstath@outlook.sa"
        ).forEach { (title, body) ->
            content.addView(card().apply {
                addView(txt(title, 15f, p.accent, bold = true))
                addView(txt(body, 13f, p.muted))
            })
        }
        content.addView(Ui.button(this@MainActivity, p, "التحقق من التحديثات") { openStoreForUpdate() })

        content.addView(card().apply {
            addView(txt("قانوني", 15f, p.accent, bold = true))
            addView(Ui.actionRow(this@MainActivity, p, Icons.SHIELD, false, "سياسة الخصوصية") {
                openUrl("https://storeappast.rf.gd/Arabize/privacy-policy.html")
            })
            addView(Ui.actionRow(this@MainActivity, p, Icons.INFO, false, "شروط الاستخدام") {
                openUrl("https://storeappast.rf.gd/Arabize/terms-and-conditions.html")
            })
        })
        content.addView(txt("© 2026 ALSTATH DEVELOPER · All Rights Reserved", 12f, p.muted, center = true).apply {
            setPadding(0, dp(18), 0, 0)
        })
        return scroll(content)
    }

    // ---------- File selection & localization ----------

    private fun pickFiles() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("text/xml", "application/xml", "application/json", "text/plain", "text/x-java-properties")
            )
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, REQUEST_PICK)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ATTACH && resultCode == RESULT_OK) {
            val picked = data?.data ?: return
            attachmentUri = picked
            attachLabel?.text = "المرفق: ${displayName(picked)}"
            return
        }
        if (requestCode != REQUEST_PICK || resultCode != RESULT_OK || data == null) return
        selectedFiles.clear()
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) selectedFiles += clip.getItemAt(i).uri
        }
        if (selectedFiles.isEmpty()) data.data?.let { selectedFiles += it }
        statusText.text = "تم اختيار ${selectedFiles.size} ملف"
    }

    private fun startLocalization() {
        if (selectedFiles.isEmpty()) {
            toast("اختر الملفات أولاً")
            return
        }
        startBtn.isEnabled = false
        logText.text = ""
        val files = selectedFiles.toList()

        Thread {
            files.forEachIndexed { index, uri ->
                try {
                    processFile(uri, index, files.size)
                } catch (e: Exception) {
                    log("  ✖ ${e.message ?: "خطأ غير معروف"}")
                    HistoryStore.add(this@MainActivity, HistoryItem(uri.lastPathSegment ?: "file", "-", "-", "ar", System.currentTimeMillis(), false, e.message ?: ""))
                }
            }
            runOnUiThread {
                startBtn.isEnabled = true
                progress.progress = 100
                toast("اكتمل التعريب ✓")
            }
        }.start()
    }

    private fun processFile(uri: Uri, fileIndex: Int, fileCount: Int) {
        val name = displayName(uri)
        log("▶ $name")

        val content = contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        val (format, entries) = FileParser.parse(name, content)
        if (entries.isEmpty()) {
            log("  ⚠ لا توجد نصوص قابلة للترجمة")
            return
        }

        val sample = entries.take(LANGUAGE_SAMPLE).joinToString(" ") { it.source }
        val languageTag = detectLanguage(sample)
        val sourceLanguage = TranslateLanguage.fromLanguageTag(languageTag)
        if (sourceLanguage == null) {
            log("  ✖ لغة غير مدعومة: $languageTag")
            return
        }
        log("  لغة المصدر: $languageTag · عدد النصوص: ${entries.size}")

        val translated = ArabicTranslator.translateAll(sourceLanguage, entries) { done, total ->
            val overall = (fileIndex * 100 + done * 100 / total) / fileCount
            runOnUiThread { progress.progress = overall }
        }

        saveToDownloads("ar_$name", FileParser.serialize(format, translated))
        log("  ✔ تم الحفظ: Downloads/$OUTPUT_FOLDER/ar_$name")
        HistoryStore.add(this, HistoryItem(name, format.name, languageTag, "ar", System.currentTimeMillis(), true, "${translated.size} نص"))
    }

    private fun detectLanguage(sample: String): String {
        val identifier = LanguageIdentification.getClient()
        try {
            return Tasks.await(identifier.identifyLanguage(sample))
        } finally {
            identifier.close()
        }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment ?: "file.txt"
    }

    private fun saveToDownloads(fileName: String, content: String) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$OUTPUT_FOLDER")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("تعذر إنشاء الملف")
        contentResolver.openOutputStream(uri)!!.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

    // ---------- Helpers ----------

    private fun log(message: String) = runOnUiThread { logText.append("$message\n") }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: android.content.ActivityNotFoundException) {
            toast("لا يوجد متصفح لفتح الرابط")
        }
    }

    private fun dp(value: Int): Int = Ui.dp(this@MainActivity, value)

    private fun txt(
        value: String,
        size: Float = 14f,
        color: Int = p.text,
        bold: Boolean = false,
        center: Boolean = false
    ): TextView = Ui.text(this@MainActivity, value, size, color, bold, center)

    private fun card(): LinearLayout = Ui.card(this@MainActivity, p)

    private fun stepCard(number: String, glyph: Int, title: String, body: String): LinearLayout =
        card().apply {
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Ui.icon(this@MainActivity, glyph, p.accent, 16f), LinearLayout.LayoutParams(dp(30), -2))
                addView(txt(title, 15f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
                addView(txt(number, 13f, p.accent, bold = true))
            })
            addView(txt(body, 13f, p.muted))
        }

    private fun iconButton(glyph: Int, onClick: () -> Unit): View =
        Ui.icon(this@MainActivity, glyph, p.text, 18f).apply {
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            setOnClickListener { onClick() }
        }

    private fun scroll(content: LinearLayout): ScrollView = ScrollView(this).apply {
        setBackgroundColor(p.bg)
        content.setPadding(dp(16), dp(16), dp(16), dp(24))
        addView(content)
    }

    // ---------- History ----------

    private fun buildHistory(): View {
        val content = Ui.column(this@MainActivity)
        content.addView(txt("سجل العمليات", 20f, p.text, bold = true))
        content.addView(txt("آخر عمليات التعريب على هذا الجهاز. مسح السجل لا يحذف أي ملف.", 13f, p.muted))
        historyList = Ui.column(this@MainActivity)
        content.addView(historyList, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        content.addView(Ui.button(this@MainActivity, p, "مسح جميع السجلات") {
            AlertDialog.Builder(this)
                .setTitle("مسح السجل")
                .setMessage("سيتم حذف سجل العمليات فقط. الملفات المحفوظة لن تتأثر.")
                .setPositiveButton("مسح") { _, _ ->
                    HistoryStore.clear(this)
                    refreshHistory()
                }
                .setNegativeButton("إلغاء", null)
                .show()
        })
        return scroll(content)
    }

    private fun refreshHistory() {
        historyList.removeAllViews()
        val items = HistoryStore.all(this)
        if (items.isEmpty()) {
            historyList.addView(txt("لا توجد عمليات بعد.", 13f, p.muted))
            return
        }
        val fmt = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US)
        items.forEach { item ->
            historyList.addView(card().apply {
                addView(txt(item.file, 14f, p.text, bold = true))
                addView(txt("${item.source} → ${item.target} · ${item.format}", 12f, p.muted))
                val status = if (item.ok) "نجحت" else "فشلت"
                addView(txt("$status · ${fmt.format(java.util.Date(item.time))}", 12f, if (item.ok) p.accent else p.muted))
                if (item.note.isNotEmpty()) addView(txt(item.note, 12f, p.muted))
            })
        }
    }

    // ---------- Help ----------

    private fun buildHelp(): View {
        val content = Ui.column(this@MainActivity)
        content.addView(txt("الدعم والمساعدة", 20f, p.text, bold = true))
        content.addView(txt("اضغط على أي عنصر لعرض الشرح التفصيلي.", 13f, p.muted))
        content.addView(
            ImageView(this).apply { setImageResource(R.drawable.help_support) },
            LinearLayout.LayoutParams(dp(150), dp(150)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8) }
        )
        content.addView(accordion(listOf(
            "البدء السريع" to "اختر الملف من الرئيسية، ثم اضغط ابدأ التعريب. تظهر النتيجة في السجل، والملف المعرّب يُحفظ في Downloads/Arabize.",
            "الصيغ المدعومة" to "strings.xml لأندرويد، وJSON بصيغة مفتاح: قيمة، وملفات .properties بصيغة key=value.",
            "المتغيرات والتنسيق" to "يحمي التطبيق الرموز مثل %s و {0} و {name} من الترجمة. إذا فقدت الترجمة أي رمز يُحتفظ بالنص الأصلي تلقائياً.",
            "الترجمة بدون إنترنت" to "يُنزَّل نموذج الترجمة مرة واحدة عند أول استخدام. بعد ذلك يعمل التعريب دون اتصال.",
            "سجل العمليات" to "يسجل كل عملية: اسم الملف، واللغتين، والوقت، والنتيجة. مسح السجل لا يحذف أي ملف.",
            "الوضع الداكن والفاتح" to "من زر الشمس أو القمر في الأعلى. يبقى التطبيق في الصفحة نفسها عند التبديل.",
            "التحديثات" to "من الإعدادات أو حول التطبيق. يفتح زر التحديث صفحة التطبيق في المتجر.",
            "إلغاء التثبيت" to "من الإعدادات. يفتح النظام نافذة الإزالة الرسمية، وتُحذف بيانات التطبيق مع التطبيق نفسه. الملفات المعرّبة في Downloads لا تُحذف.",
            "الإبلاغ عن مشكلة" to "من اتصل بنا اختر مشكلة تقنية، وأرفق معلومات الجهاز بعد مراجعتها، وسيفتح التطبيق بريدك جاهزاً."
        )))
        content.addView(Ui.button(this@MainActivity, p, "تواصل معنا") { show("contact") })
        return scroll(content)
    }

    // ---------- Contact ----------

    private fun field(hint: String, lines: Int = 1): EditText = EditText(this).apply {
        this.hint = hint
        setTextColor(p.text)
        setHintTextColor(p.muted)
        textSize = 14f
        minLines = lines
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = Theme.card(p, dp(12).toFloat(), dp(1))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
    }

    private fun buildContact(): View {
        val content = Ui.column(this@MainActivity)
        content.addView(txt("اتصل بنا", 20f, p.text, bold = true))
        content.addView(ImageView(this).apply { setImageResource(R.drawable.help_support) },
            LinearLayout.LayoutParams(dp(110), dp(110)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        content.addView(txt("أرسل ملاحظتك أو مشكلتك، وسيفتح التطبيق بريدك جاهزاً بكل التفاصيل.", 13f, p.muted))

        val name = field("الاسم الكامل")
        val email = field("البريد الإلكتروني")
        email.inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        val phone = field("رقم الهاتف (اختياري)")
        phone.inputType = android.text.InputType.TYPE_CLASS_PHONE

        val types = listOf("مشكلة تقنية", "طلب إضافة ميزة", "اقتراح", "استفسار", "مشكلة في الترجمة", "أخرى")
        var selectedType = types[0]
        val chipBox = Ui.column(this@MainActivity)
        fun renderChips() {
            chipBox.removeAllViews()
            types.chunked(2).forEach { pair ->
                chipBox.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    pair.forEach { t ->
                        addView(TextView(this@MainActivity).apply {
                            text = t
                            textSize = 13f
                            gravity = Gravity.CENTER
                            setTextColor(if (t == selectedType) 0xFFFFFFFF.toInt() else p.text)
                            setPadding(dp(8), dp(10), dp(8), dp(10))
                            background = if (t == selectedType) {
                                Theme.gradient(p, dp(10).toFloat())
                            } else {
                                Theme.card(p, dp(10).toFloat(), dp(1))
                            }
                            setOnClickListener {
                                selectedType = t
                                renderChips()
                            }
                        }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
                    }
                }, LinearLayout.LayoutParams(-1, -2))
            }
        }
        renderChips()

        val message = field("اكتب رسالتك", 5)

        val deviceSwitch = Switch(this)
        val deviceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(txt("إرفاق معلومات الجهاز (بعد مراجعتها)", 13f, p.text), LinearLayout.LayoutParams(0, -2, 1f))
            addView(deviceSwitch)
        }

        val attachText = txt(attachmentUri?.let { "المرفق: ${displayName(it)}" } ?: "لا يوجد مرفق", 12f, p.muted)
        attachLabel = attachText

        content.addView(card().apply {
            addView(txt("الاسم والبريد", 14f, p.accent, bold = true))
            addView(name)
            addView(email)
            addView(phone)
        })
        content.addView(card().apply {
            addView(txt("نوع الرسالة", 14f, p.accent, bold = true))
            addView(chipBox)
            addView(message)
            addView(deviceRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        })
        content.addView(card().apply {
            addView(txt("المرفقات", 14f, p.accent, bold = true))
            addView(attachText)
            addView(Ui.button(this@MainActivity, p, "إرفاق ملف") { pickAttachment() })
        })
        content.addView(Ui.button(this@MainActivity, p, "مراجعة وإرسال") {
            val n = name.text.toString().trim()
            val e = email.text.toString().trim()
            val m = message.text.toString().trim()
            when {
                n.isEmpty() -> toast("أدخل الاسم الكامل")
                !android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches() -> toast("البريد الإلكتروني غير صحيح")
                m.length < 10 -> toast("اكتب رسالة لا تقل عن 10 أحرف")
                else -> confirmAndSend(n, e, phone.text.toString().trim(), selectedType, m, deviceSwitch.isChecked)
            }
        })
        content.addView(Ui.button(this@MainActivity, p, "نسخ نص الرسالة") {
            val body = composeBody(
                name.text.toString().trim(), email.text.toString().trim(), phone.text.toString().trim(),
                selectedType, message.text.toString().trim(), deviceSwitch.isChecked
            )
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Arabize", body))
            toast("تم نسخ الرسالة")
        })
        return scroll(content)
    }

    private fun pickAttachment() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }, REQUEST_ATTACH)
    }

    private fun composeBody(
        name: String, email: String, phone: String, topic: String, msg: String, withDevice: Boolean
    ): String = buildString {
        appendLine("الاسم: $name")
        appendLine("البريد: $email")
        appendLine("الهاتف: ${phone.ifEmpty { "غير مذكور" }}")
        appendLine("نوع الرسالة: $topic")
        appendLine()
        appendLine(msg)
        if (withDevice) {
            appendLine()
            appendLine("--- معلومات الجهاز ---")
            append(deviceInfo())
        }
    }

    // Shows the exact content first, then opens the mail app with everything prefilled.
    private fun confirmAndSend(
        name: String, email: String, phone: String, topic: String, msg: String, withDevice: Boolean
    ) {
        val body = composeBody(name, email, phone, topic, msg, withDevice)
        val file = attachmentUri
        val shown = if (file != null) body + "\n\nالمرفق: " + displayName(file) else body
        AlertDialog.Builder(this)
            .setTitle("مراجعة الرسالة قبل الإرسال")
            .setMessage(shown)
            .setPositiveButton("فتح البريد للإرسال") { _, _ ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "message/rfc822"
                    putExtra(Intent.EXTRA_EMAIL, arrayOf("alstath@outlook.sa"))
                    putExtra(Intent.EXTRA_SUBJECT, "[Arabize] $topic")
                    putExtra(Intent.EXTRA_TEXT, body)
                    if (file != null) {
                        putExtra(Intent.EXTRA_STREAM, file)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                try {
                    startActivity(intent)
                } catch (e: android.content.ActivityNotFoundException) {
                    toast("لا يوجد تطبيق بريد على هذا الجهاز")
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    // Only non-identifying device details. No IMEI, serial number or account data.
    private fun deviceInfo(): String = buildString {
        appendLine("الشركة: ${android.os.Build.MANUFACTURER}")
        appendLine("الطراز: ${android.os.Build.MODEL}")
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("إصدار التطبيق: $VERSION")
        append("لغة الجهاز: ${java.util.Locale.getDefault().language}")
    }

    // ---------- Shared UI helpers ----------

    private fun optionCard(glyph: Int, title: String, body: String, badge: String?): LinearLayout = card().apply {
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.icon(this@MainActivity, glyph, p.accent, 18f), LinearLayout.LayoutParams(dp(34), dp(34)))
            addView(txt(title, 15f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
            if (badge != null) addView(txt(badge, 11f, p.accent, bold = true))
        })
        addView(txt(body, 13f, p.muted))
    }

    private fun socialButton(res: Int, label: String, tint: Int, onClick: () -> Unit): View = ImageView(this).apply {
        setImageResource(res)
        setPadding(dp(10), dp(10), dp(10), dp(10))
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(tint)
        }
        contentDescription = label
        layoutParams = LinearLayout.LayoutParams(dp(54), dp(54)).apply {
            marginStart = dp(8)
            marginEnd = dp(8)
        }
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(90).start()
                MotionEvent.ACTION_UP -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                    onClick()
                }
                MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
            }
            true
        }
    }

    // Accordion: opening one item closes the others.
    private fun accordion(items: List<Pair<String, String>>): LinearLayout {
        val column = Ui.column(this@MainActivity)
        val closers = mutableListOf<() -> Unit>()
        items.forEach { (question, answer) ->
            val chevron = Ui.icon(this@MainActivity, Icons.CHEVRON, p.accent, 16f)
            val body = txt(answer, 13f, p.muted).apply {
                visibility = View.GONE
                setPadding(0, dp(8), 0, 0)
            }
            var open = false
            fun setOpen(value: Boolean) {
                open = value
                body.visibility = if (value) View.VISIBLE else View.GONE
                chevron.rotation = if (value) -90f else 0f
            }
            closers += { setOpen(false) }
            column.addView(card().apply {
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(txt(question, 14f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
                    addView(chevron)
                    setOnClickListener {
                        val wasOpen = open
                        closers.forEach { it() }
                        if (!wasOpen) setOpen(true)
                    }
                })
                addView(body)
            })
        }
        return column
    }

    // Opens the store listing. Works once the app is published on Google Play.
    private fun openStoreForUpdate() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))
        } catch (e: android.content.ActivityNotFoundException) {
            openUrl("https://play.google.com/store/apps/details?id=$packageName")
        }
    }

    // ---------- Voice translation ----------

    private fun buildVoice(): View {
        val content = Ui.column(this@MainActivity)
        content.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.voice_banner)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(18).toFloat() }
            },
            LinearLayout.LayoutParams(-1, dp(170))
        )
        content.addView(txt("التعريب الصوتي", 20f, p.text, bold = true).apply { setPadding(0, dp(12), 0, 0) })
        content.addView(txt("يستمع التطبيق إلى الصوت ويترجمه، ويعرض النتيجة في نافذة شفافة فوق التطبيقات الأخرى.", 13f, p.muted))

        content.addView(card().apply {
            voiceStatus = txt("متوقف", 14f, p.muted)
            addView(voiceStatus)
            voiceButton = Ui.button(this@MainActivity, p, "بدء الاستماع") { toggleVoice() }
            addView(voiceButton)
            addView(Ui.button(this@MainActivity, p, "إدارة نماذج الصوت") { show("models") })
            addView(txt("بعد التشغيل تظهر أيقونة التطبيق فوق الشاشة. اضغط عليها لفتح نافذة الترجمة، واسحبها إلى أي مكان.", 12f, p.muted))
        })

        content.addView(card().apply {
            addView(txt("لغة الاستماع", 14f, p.accent, bold = true))
            addView(chipRow(VoiceSettings.LANGUAGES.map { it.label }, VoiceSettings.sourceIndex(this@MainActivity)) {
                VoiceSettings.set(this@MainActivity, "source", it)
            })
            addView(txt("لغة الترجمة", 14f, p.accent, bold = true).apply { setPadding(0, dp(12), 0, 0) })
            addView(chipRow(VoiceSettings.LANGUAGES.map { it.label }, VoiceSettings.targetIndex(this@MainActivity)) {
                VoiceSettings.set(this@MainActivity, "target", it)
            })
        })

        content.addView(card().apply {
            addView(txt("الترجمة المنطوقة", 14f, p.accent, bold = true))
            addView(chipRow(listOf("إيقاف", "تشغيل"), if (VoiceSettings.speakEnabled(this@MainActivity)) 1 else 0) {
                VoiceSettings.set(this@MainActivity, "speak", it)
            })
        })
        content.addView(card().apply {
            addView(txt("مصدر الصوت", 14f, p.accent, bold = true))
            addView(chipRow(listOf("لا شيء", "الميكروفون", "الاثنان معاً"), VoiceSettings.audioSource(this@MainActivity)) {
                VoiceSettings.set(this@MainActivity, "audio", it)
            })
            addView(txt("تعريب صوت النظام (صوت الألعاب مباشرة) غير متاح بعد. أندرويد لا يسمح بالتقاط صوت أغلب التطبيقات، ويحتاج التحويل إلى نص محرك تعرف مستقلاً يعمل دون إنترنت.", 12f, p.muted))
        })
        content.addView(card().apply {
            addView(txt("عرض النص", 14f, p.accent, bold = true))
            addView(chipRow(listOf("الاثنان", "الترجمة فقط", "الاستماع فقط"), VoiceSettings.displayMode(this@MainActivity)) {
                VoiceSettings.set(this@MainActivity, "display", it)
            })
            addView(txt("اتجاه النافذة", 14f, p.accent, bold = true).apply { setPadding(0, dp(12), 0, 0) })
            addView(chipRow(listOf("عمودي", "أفقي"), if (VoiceSettings.horizontal(this@MainActivity)) 1 else 0) {
                VoiceSettings.set(this@MainActivity, "orientation", it)
            })
        })
        content.addView(card().apply {
            addView(txt("مظهر النافذة", 14f, p.accent, bold = true))
            addView(txt("حجم الخط", 12f, p.muted))
            addView(seek(12, 30, VoiceSettings.fontSp(this@MainActivity)) { VoiceSettings.set(this@MainActivity, "font", it) })
            addView(txt("الشفافية", 12f, p.muted))
            addView(seek(20, 100, VoiceSettings.opacity(this@MainActivity)) { VoiceSettings.set(this@MainActivity, "opacity", it) })
            addView(txt("لون النص", 12f, p.muted))
            addView(chipRow(VoiceSettings.TEXT_COLORS.map { it.first }, VoiceSettings.colorIndex(this@MainActivity)) {
                VoiceSettings.set(this@MainActivity, "color", it)
            })
        })
        return scroll(content)
    }

    private fun chipRow(labels: List<String>, selected: Int, onPick: (Int) -> Unit): View {
        var current = selected
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
        }
        fun render() {
            row.removeAllViews()
            labels.forEachIndexed { i, label ->
                row.addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(if (i == current) 0xFFFFFFFF.toInt() else p.text)
                    setPadding(dp(14), dp(9), dp(14), dp(9))
                    background = if (i == current) Theme.gradient(p, dp(20).toFloat()) else Theme.card(p, dp(20).toFloat(), dp(1))
                    setOnClickListener {
                        current = i
                        onPick(i)
                        render()
                    }
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
            }
        }
        render()
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun seek(min: Int, max: Int, value: Int, onChange: (Int) -> Unit): View = SeekBar(this).apply {
        this.max = max - min
        progress = value - min
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, position: Int, fromUser: Boolean) {
                if (fromUser) onChange(position + min)
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
    }

    private fun toggleVoice() {
        if (VoiceService.running) {
            stopService(Intent(this, VoiceService::class.java))
            refreshVoice(false)
            return
        }
        if (VoiceSettings.audioSource(this) == 0) {
            toast("اختر مصدر الصوت أولاً")
            return
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_AUDIO
            )
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("امنح إذن الظهور فوق التطبيقات، ثم اضغط بدء مرة أخرى")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        startForegroundService(Intent(this, VoiceService::class.java))
        refreshVoice(true)
    }

    private fun refreshVoice(on: Boolean) {
        voiceStatus.text = if (on) "يعمل: الاستماع والترجمة نشطان" else "متوقف"
        voiceButton.text = if (on) "إيقاف" else "بدء الاستماع"
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_AUDIO) return
        if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toggleVoice()
        } else {
            toast("يلزم إذن الميكروفون لتشغيل التعريب الصوتي")
        }
    }

    private fun goBack() {
        val previous = backStack.removeLastOrNull() ?: "home"
        show(previous, remember = false)
    }

    override fun onBackPressed() {
        if (currentScreen != "home") goBack() else super.onBackPressed()
    }

    // ---------- Speech models ----------

    private lateinit var modelsList: LinearLayout

    private fun buildModels(): View {
        val content = Ui.column(this)
        content.addView(txt("نماذج الصوت", 20f, p.text, bold = true))
        content.addView(txt("تُنزَّل النماذج من موقع Vosk الرسمي عند الطلب، ولا تُضاف إلى ملف التطبيق. كل نموذج يُفحص قبل تفعيله.", 13f, p.muted))
        modelsList = Ui.column(this)
        content.addView(modelsList, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        return scroll(content)
    }

    private fun refreshModels() {
        modelsList.removeAllViews()
        VoskModels.load(this).forEach { model ->
            modelsList.addView(card().apply {
                addView(txt(model.name, 15f, p.text, bold = true))
                val installed = VoskModels.isInstalled(this@MainActivity, model.lang)
                val status = when {
                    model.url == null -> "لا يوجد نموذج مؤكد لهذه اللغة بعد"
                    installed -> "مثبت · ${model.sizeMb} MB"
                    else -> "غير مثبت · ${model.sizeMb} MB"
                }
                val statusView = txt(status, 12f, p.muted)
                addView(statusView)
                val bar = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100
                    visibility = View.GONE
                }
                addView(bar, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(8) })
                if (model.url != null) {
                    if (installed) {
                        addView(Ui.button(this@MainActivity, p, "حذف النموذج") { deleteModel(model.lang) })
                        addView(Ui.button(this@MainActivity, p, "إعادة التنزيل") { downloadModel(model.lang, statusView, bar) })
                    } else {
                        addView(Ui.button(this@MainActivity, p, "تنزيل") { downloadModel(model.lang, statusView, bar) })
                    }
                }
            })
        }
    }

    private fun downloadModel(lang: String, status: TextView, bar: ProgressBar) {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_LANG to lang))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        val manager = WorkManager.getInstance(this)
        manager.enqueueUniqueWork(VoskModels.workName(lang), ExistingWorkPolicy.REPLACE, request)
        bar.visibility = View.VISIBLE
        Thread {
            while (true) {
                val info = manager.getWorkInfosForUniqueWork(VoskModels.workName(lang)).get().firstOrNull() ?: break
                val pct = info.progress.getInt(ModelDownloadWorker.KEY_PROGRESS, 0)
                val finished = info.state.isFinished
                runOnUiThread {
                    bar.progress = pct
                    status.text = when {
                        finished && info.state == WorkInfo.State.SUCCEEDED -> "تم التثبيت بنجاح"
                        finished -> "فشل: " + (info.outputData.getString(ModelDownloadWorker.KEY_ERROR) ?: "خطأ غير معروف")
                        else -> "جارٍ التنزيل $pct%"
                    }
                }
                if (finished) {
                    runOnUiThread { refreshModels() }
                    break
                }
                Thread.sleep(700)
            }
        }.start()
    }

    private fun deleteModel(lang: String) {
        Thread {
            VoskModels.dir(this@MainActivity, lang).deleteRecursively()
            runOnUiThread { refreshModels() }
        }.start()
    }
}
