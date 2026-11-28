package com.alstath.arabize

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage

class MainActivity : Activity() {

    companion object {
        private const val REQUEST_PICK = 1
        private const val COLOR_BACKGROUND = 0xFF0B1220.toInt()
        private const val COLOR_CARD = 0xFF131D2F.toInt()
        private const val COLOR_BORDER = 0xFF22304A.toInt()
        private const val COLOR_GOLD = 0xFFD4A84B.toInt()
        private const val COLOR_TEXT = 0xFFE8EDF6.toInt()
        private const val COLOR_MUTED = 0xFF8A97B0.toInt()
        private const val COLOR_BUTTON_TEXT = 0xFF1A1200.toInt()
        private const val OUTPUT_FOLDER = "Arabize"
        private const val LANGUAGE_SAMPLE_SIZE = 30
    }

    private val selectedFiles = mutableListOf<Uri>()
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var startButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildScreen())
    }

    // ---------- UI ----------

    private fun buildScreen(): View {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(COLOR_BACKGROUND)
            fitsSystemWindows = true
        }
        val root = column().apply { setPadding(dp(18), dp(28), dp(18), dp(24)) }
        scroll.addView(root)

        root.addView(text("معرّب ستوديو", 26f, COLOR_GOLD, bold = true).apply { gravity = Gravity.CENTER })
        root.addView(text("Arabize Studio · Game Localization", 12f, COLOR_MUTED).apply { gravity = Gravity.CENTER })

        root.addView(card().apply {
            addView(text("1 · اختيار ملفات اللعبة", 15f, COLOR_GOLD, bold = true))
            addView(text("ارفع ملفات النصوص: strings.xml أو JSON أو .properties", 13f, COLOR_MUTED))
            addView(button("اختيار الملفات") { pickFiles() }, matchWrapWithMargin())
            statusText = text("لم يتم اختيار ملفات", 13f, COLOR_TEXT)
            addView(statusText)
        })

        root.addView(card().apply {
            addView(text("2 · التعريب", 15f, COLOR_GOLD, bold = true))
            addView(text(
                "يتم كشف لغة كل ملف تلقائياً ثم ترجمته إلى العربية مع الحفاظ على المتغيرات مثل %s و {0}. " +
                    "الملفات المترجمة تُحفظ في Downloads/$OUTPUT_FOLDER.",
                13f, COLOR_MUTED
            ))
            startButton = button("ابدأ التعريب") { startLocalization() }
            addView(startButton, matchWrapWithMargin())
            progressBar = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
            }
            addView(progressBar, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(10) })
        })

        root.addView(card().apply {
            addView(text("السجل", 15f, COLOR_GOLD, bold = true))
            logText = text("", 12f, COLOR_TEXT).apply { typeface = Typeface.MONOSPACE }
            addView(logText)
        })

        root.addView(card().apply {
            addView(text("حقوق النشر © ALSTATH DEVE", 15f, COLOR_GOLD, bold = true).apply { gravity = Gravity.CENTER })
            addView(text("روابط التواصل", 13f, COLOR_MUTED).apply { gravity = Gravity.CENTER })
            addView(button("واتساب · +964 772 161 5070") { openUrl("https://wa.me/9647721615070") }, matchWrapWithMargin())
            addView(button("تيليغرام · ALSTATH") { openUrl("https://t.me/ALSTATH") }, matchWrapWithMargin())
            addView(button("YouTube · ALSTATH") { openUrl("https://www.youtube.com/@ALSTATH") }, matchWrapWithMargin())
        })

        return scroll
    }

    // ---------- File selection ----------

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

    // ---------- Localization pipeline ----------

    private fun startLocalization() {
        if (selectedFiles.isEmpty()) {
            toast("اختر الملفات أولاً")
            return
        }
        startButton.isEnabled = false
        logText.text = ""
        val files = selectedFiles.toList()

        Thread {
            files.forEachIndexed { fileIndex, uri ->
                try {
                    processFile(uri, fileIndex, files.size)
                } catch (e: Exception) {
                    log("  ✖ ${e.message ?: "خطأ غير معروف"}")
                }
            }
            runOnUiThread {
                startButton.isEnabled = true
                progressBar.progress = 100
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

        val sample = entries.take(LANGUAGE_SAMPLE_SIZE).joinToString(" ") { it.source }
        val languageTag = detectLanguage(sample)
        val sourceLanguage = TranslateLanguage.fromLanguageTag(languageTag)
        if (sourceLanguage == null) {
            log("  ✖ لغة غير مدعومة: $languageTag")
            return
        }
        log("  لغة المصدر: $languageTag · عدد النصوص: ${entries.size}")

        val translated = ArabicTranslator.translateAll(sourceLanguage, entries) { done, total ->
            val overall = (fileIndex * 100 + done * 100 / total) / fileCount
            runOnUiThread { progressBar.progress = overall }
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

    // ---------- Helpers ----------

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

    private fun log(message: String) = runOnUiThread { logText.append("$message\n") }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun openUrl(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply {
            setColor(COLOR_CARD)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), COLOR_BORDER)
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
    }

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setLineSpacing(0f, 1.3f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(COLOR_BUTTON_TEXT)
        setBackgroundColor(COLOR_GOLD)
        setOnClickListener { onClick() }
    }

    private fun matchWrapWithMargin() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
}
