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
        private const val LANGUAGE_SAMPLE = 30
        private const val OUTPUT_FOLDER = "Arabize"
        private const val VERSION = "1.0.0"
    }

    private lateinit var p: Palette
    private lateinit var drawer: DrawerLayout
    private lateinit var titleView: TextView
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var startBtn: TextView
    private lateinit var appsList: LinearLayout

    private val navRows = mutableMapOf<String, LinearLayout>()
    private val screens = mutableMapOf<String, View>()
    private val selectedFiles = mutableListOf<Uri>()

    private val navItems = listOf(
        Triple("home", "الرئيسية", Icons.HOME),
        Triple("apps", "التطبيقات", Icons.GAMEPAD),
        Triple("settings", "الإعدادات", Icons.GEAR),
        Triple("about", "حول التطبيق", Icons.INFO)
    )

    // ---------- Lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = Theme.palette(this)
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg

        val content = Ui.column(this).apply { setBackgroundColor(p.bg) }
        content.addView(buildHeader())

        val frame = FrameLayout(this)
        screens["home"] = buildHome()
        screens["apps"] = buildApps()
        screens["settings"] = buildSettings()
        screens["about"] = buildAbout()
        screens.values.forEach { frame.addView(it) }
        content.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))

        drawer = DrawerLayout(this)
        drawer.addView(content, DrawerLayout.LayoutParams(-1, -1))
        drawer.addView(
            buildDrawer(),
            DrawerLayout.LayoutParams(dp(290), -1).apply { gravity = Gravity.START }
        )
        setContentView(drawer)
        show("home")
    }

    private fun show(id: String) {
        screens.forEach { (key, view) ->
            view.visibility = if (key == id) View.VISIBLE else View.GONE
        }
        navRows.forEach { (key, row) ->
            val selected = key == id
            row.background = if (selected) Theme.gradient(p, dp(14).toFloat()) else null
            for (i in 0 until row.childCount) {
                (row.getChildAt(i) as? TextView)?.setTextColor(if (selected) 0xFFFFFFFF.toInt() else p.text)
            }
        }
        titleView.text = navItems.first { it.first == id }.second
        if (id == "apps") refreshApps()
    }

    // ---------- Header & drawer ----------

    private fun buildHeader(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(10), dp(14), dp(10))
        setBackgroundColor(p.card)

        addView(iconButton(Icons.BARS) { drawer.openDrawer(Gravity.START) })
        titleView = txt("", 18f, p.text, bold = true)
        addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        addView(
            ImageView(this@MainActivity).apply { setImageResource(R.drawable.ic_logo) },
            LinearLayout.LayoutParams(dp(34), dp(34))
        )
        addView(iconButton(if (Theme.isDark(this@MainActivity)) Icons.SUN else Icons.MOON) {
            Theme.setDark(this@MainActivity, !Theme.isDark(this@MainActivity))
            recreate()
        })
    }

    private fun buildDrawer(): View = Ui.column(this).apply {
        setBackgroundColor(p.card)
        setPadding(dp(20), dp(48), dp(20), dp(24))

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
    }

    private fun navRow(id: String, label: String, glyph: String): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }
            addView(Ui.icon(this@MainActivity, glyph, p.text, 17f), LinearLayout.LayoutParams(dp(30), -2))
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
        val content = Ui.column(this)

        content.addView(Ui.column(this).apply {
            background = Theme.gradient(p, dp(20).toFloat())
            setPadding(dp(20), dp(20), dp(20), dp(20))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) }
            addView(txt("تعريب الألعاب بذكاء", 20f, 0xFFFFFFFF.toInt(), bold = true))
            addView(txt("ترجمة احترافية إلى العربية مع حماية المتغيرات والتنسيق", 13f, 0xE6FFFFFF.toInt()))
        })

        content.addView(stepCard("1", Icons.FOLDER, "اختيار ملفات اللعبة", "ارفع strings.xml أو JSON أو .properties").apply {
            addView(Ui.button(this@MainActivity, p, "اختيار الملفات") { pickFiles() })
            statusText = txt("لم يتم اختيار ملفات", 13f, p.muted)
            addView(statusText)
        })

        content.addView(stepCard("2", Icons.GLOBE, "التعريب التلقائي", "كشف اللغة ثم ترجمة النصوص مع حماية المتغيرات مثل %s و {0}"))

        content.addView(stepCard("3", Icons.ROCKET, "ابدأ التعريب", "الملفات المترجمة تُحفظ في Downloads/$OUTPUT_FOLDER").apply {
            startBtn = Ui.button(this@MainActivity, p, "ابدأ التعريب") { startLocalization() }
            addView(startBtn)
            progress = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
            addView(progress, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(12) })
        })

        content.addView(card().apply {
            addView(txt("السجل", 15f, p.accent, bold = true))
            logText = txt("جاهز.", 12f, p.muted)
            logText.typeface = Typeface.MONOSPACE
            addView(logText)
        })

        return scroll(content)
    }

    private fun buildApps(): View {
        val content = Ui.column(this)
        content.addView(txt("التطبيقات المثبتة", 16f, p.text, bold = true))
        content.addView(txt("اختر تطبيقاً لعرض معلوماته. لتعريبه، استخرج ملف النصوص من مشروعه وارفعه من الرئيسية.", 13f, p.muted))
        appsList = Ui.column(this)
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
        val row = Ui.card(this, p).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            ImageView(this).apply { setImageDrawable(packageManager.getApplicationIcon(info)) },
            LinearLayout.LayoutParams(dp(40), dp(40))
        )
        val texts = Ui.column(this).apply { setPadding(dp(12), 0, 0, 0) }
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
        val content = Ui.column(this)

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
            addView(txt("معلومات", 15f, p.accent, bold = true))
            addView(txt("الإصدار $VERSION", 13f, p.muted))
            addView(txt("اللغات المدعومة تُكتشف تلقائياً عبر ML Kit", 13f, p.muted))
        })

        return scroll(content)
    }

    private fun buildAbout(): View {
        val content = Ui.column(this)

        content.addView(
            ImageView(this).apply { setImageResource(R.drawable.ic_logo) },
            LinearLayout.LayoutParams(dp(110), dp(110)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            }
        )
        content.addView(txt("معرّب ستوديو", 24f, p.text, bold = true, center = true))
        content.addView(txt("Arabize Studio · v$VERSION", 12f, p.muted, center = true))

        content.addView(card().apply {
            addView(txt("عن التطبيق", 15f, p.accent, bold = true))
            addView(txt(
                "معرّب ستوديو أداة احترافية لتعريب ملفات الألعاب والتطبيقات إلى العربية. " +
                    "تكشف لغة الملفات تلقائياً، وتترجمها على جهازك، وتحافظ على المتغيرات والتنسيق.",
                13f, p.muted
            ))
        })

        content.addView(card().apply {
            addView(txt("تواصل معنا", 15f, p.accent, bold = true))
            addView(Ui.actionRow(this@MainActivity, p, Icons.WHATSAPP, true, "واتساب · +964 772 161 5070") {
                openUrl("https://wa.me/9647721615070")
            })
            addView(Ui.actionRow(this@MainActivity, p, Icons.TELEGRAM, true, "تيليغرام · ALSTATH") {
                openUrl("https://t.me/ALSTATH")
            })
            addView(Ui.actionRow(this@MainActivity, p, Icons.YOUTUBE, true, "YouTube · ALSTATH") {
                openUrl("https://www.youtube.com/@ALSTATH")
            })
        })

        content.addView(txt("© 2026 ALSTATH DEVE · جميع الحقوق محفوظة", 12f, p.muted, center = true).apply {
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

    private fun openUrl(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun dp(value: Int): Int = Ui.dp(this, value)

    private fun txt(
        value: String,
        size: Float = 14f,
        color: Int = p.text,
        bold: Boolean = false,
        center: Boolean = false
    ): TextView = Ui.text(this, value, size, color, bold, center)

    private fun card(): LinearLayout = Ui.card(this, p)

    private fun stepCard(number: String, glyph: String, title: String, body: String): LinearLayout =
        card().apply {
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Ui.icon(this@MainActivity, glyph, p.accent, 18f), LinearLayout.LayoutParams(dp(30), -2))
                addView(txt(title, 15f, p.text, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
                addView(txt(number, 13f, p.accent, bold = true))
            })
            addView(txt(body, 13f, p.muted))
        }

    private fun iconButton(glyph: String, onClick: () -> Unit): TextView =
        Ui.icon(this, glyph, p.text, 18f).apply {
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            setOnClickListener { onClick() }
        }

    private fun scroll(content: LinearLayout): ScrollView = ScrollView(this).apply {
        setBackgroundColor(p.bg)
        content.setPadding(dp(16), dp(16), dp(16), dp(24))
        addView(content)
    }
}
