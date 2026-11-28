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
import android.widget.*
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage

class MainActivity : Activity() {
    private val picked = mutableListOf<Uri>()
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var bar: ProgressBar
    private lateinit var btnStart: Button

    companion object {
        private const val REQ_PICK = 1
        private val C_BG = 0xFF0B1220.toInt()
        private val C_CARD = 0xFF131D2F.toInt()
        private val C_GOLD = 0xFFD4A84B.toInt()
        private val C_TEXT = 0xFFE8EDF6.toInt()
        private val C_MUTED = 0xFF8A97B0.toInt()
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContentView(buildUi())
    }

    private fun buildUi(): View {
        val root = ScrollView(this).apply { setBackgroundColor(C_BG); fitsSystemWindows = true }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(28), dp(18), dp(24))
        }
        root.addView(col)

        col.addView(tv("معرّب ستوديو", 26f, C_GOLD, bold = true).apply { gravity = Gravity.CENTER })
        col.addView(tv("Arabize Studio · Game Localization", 12f, C_MUTED).apply { gravity = Gravity.CENTER })

        col.addView(card().apply {
            addView(tv("1 · اختيار ملفات اللعبة", 15f, C_GOLD, bold = true))
            addView(tv("ارفع ملفات النصوص: strings.xml أو JSON أو .properties", 13f, C_MUTED))
            addView(btn("اختيار الملفات") { pick() }, lp())
            status = tv("لم يتم اختيار ملفات", 13f, C_TEXT)
            addView(status)
        })

        col.addView(card().apply {
            addView(tv("2 · التعريب", 15f, C_GOLD, bold = true))
            addView(tv("يتم كشف لغة كل ملف تلقائياً ثم ترجمته إلى العربية مع الحفاظ على المتغيرات مثل %s و {0}. الملفات المترجمة تُحفظ في Downloads/Arabize.", 13f, C_MUTED))
            btnStart = btn("ابدأ التعريب") { start() }
            addView(btnStart, lp())
            bar = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
            addView(bar, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(10) })
        })

        logView = tv("", 12f, C_TEXT).apply { typeface = Typeface.MONOSPACE }
        col.addView(card().apply {
            addView(tv("السجل", 15f, C_GOLD, bold = true))
            addView(logView)
        })

        col.addView(card().apply {
            addView(tv("حقوق النشر © ALSTATH DEVE", 15f, C_GOLD, bold = true).apply { gravity = Gravity.CENTER })
            addView(tv("روابط التواصل", 13f, C_MUTED).apply { gravity = Gravity.CENTER })
            addView(btn("واتساب · +964 772 161 5070") { open("https://wa.me/9647721615070") }, lp())
            addView(btn("تيليغرام · ALSTATH") { open("https://t.me/ALSTATH") }, lp())
            addView(btn("YouTube · ALSTATH") { open("https://www.youtube.com/@ALSTATH") }, lp())
        })
        return root
    }

    private fun pick() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/xml", "application/xml", "application/json", "text/plain", "text/x-java-properties"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }, REQ_PICK)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null) return
        picked.clear()
        data.clipData?.let { for (i in 0 until it.itemCount) picked += it.getItemAt(i).uri }
        if (picked.isEmpty()) data.data?.let { picked += it }
        status.text = "تم اختيار ${picked.size} ملف"
    }

    private fun start() {
        if (picked.isEmpty()) { toast("اختر الملفات أولاً"); return }
        btnStart.isEnabled = false
        logView.text = ""
        val files = picked.toList()
        Thread {
            files.forEachIndexed { idx, uri ->
                try {
                    val name = displayName(uri)
                    log("▶ $name")
                    val text = contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                    val (fmt, entries) = Parser.parse(name, text)
                    if (entries.isEmpty()) { log("  ⚠ لا توجد نصوص"); return@forEachIndexed }

                    val lid = LanguageIdentification.getClient()
                    val sample = entries.take(30).joinToString(" ") { it.src }
                    val code = Tasks.await(lid.identifyLanguage(sample))
                    lid.close()
                    val src = TranslateLanguage.fromLanguageTag(code)
                    if (src == null) { log("  ✖ لغة غير مدعومة: $code"); return@forEachIndexed }
                    log("  لغة المصدر: $code · عدد النصوص: ${entries.size}")

                    val translated = Translator.translateAll(src, entries) { done, total ->
                        runOnUiThread { bar.progress = ((idx * 100) + done * 100 / total) / files.size }
                    }
                    saveToDownloads("ar_$name", Parser.write(fmt, translated))
                    log("  ✔ تم الحفظ: Downloads/Arabize/ar_$name")
                } catch (e: Exception) {
                    log("  ✖ ${e.message ?: "خطأ غير معروف"}")
                }
            }
            runOnUiThread {
                btnStart.isEnabled = true
                bar.progress = 100
                toast("اكتمل التعريب ✓")
            }
        }.start()
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use {
            if (it.moveToFirst()) {
                val i = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0) return it.getString(i)
            }
        }
        return uri.lastPathSegment ?: "file.txt"
    }

    private fun saveToDownloads(name: String, content: String) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Arabize")
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw Exception("تعذر إنشاء الملف")
        contentResolver.openOutputStream(uri)!!.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

    private fun log(msg: String) = runOnUiThread { logView.append(msg + "\n") }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun open(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tv(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        setLineSpacing(0f, 1.3f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = GradientDrawable().apply {
            setColor(C_CARD)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), 0xFF22304A.toInt())
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
    }

    private fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(0xFF1A1200.toInt())
        setBackgroundColor(C_GOLD)
        setOnClickListener { onClick() }
    }

    private fun lp() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
}
