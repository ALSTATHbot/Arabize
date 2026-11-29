package com.alstath.arabize

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

class VoiceService : Service() {

    companion object {
        const val CHANNEL_ID = "voice_translation"
        const val NOTIF_ID = 41
        const val ACTION_STOP = "com.alstath.arabize.STOP_VOICE"
        const val SAMPLE_HZ = 16000
        @Volatile var running = false
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var bubble: ImageView
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panel: LinearLayout
    private lateinit var panelParams: WindowManager.LayoutParams
    private lateinit var panelText: TextView
    private var closeTarget: ImageView? = null
    private var bubbleShown = false
    private var panelShown = false
    private var listening = false
    private var translator: Translator? = null
    private var pairKey = ""
    private val history = mutableListOf<Pair<String, String>>()
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        main.post { applyStyle() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        VoiceSettings.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "التعريب الصوتي", NotificationManager.IMPORTANCE_LOW)
        )
        tts = TextToSpeech(this) { status -> ttsReady = status == TextToSpeech.SUCCESS }
        buildBubble()
        buildPanel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, VoiceService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("التعريب الصوتي يعمل")
            .setContentText("الترجمة تعمل فوق التطبيقات")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopIntent)
            .build()
        startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!bubbleShown && !panelShown) showBubbleView()
        if (!listening && usesMicrophone()) startListening()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        listening = false
        main.removeCallbacksAndMessages(null)
        translator?.close()
        tts?.stop()
        tts?.shutdown()
        VoiceSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        saveTranscript()
        if (bubbleShown) detach(bubble)
        if (panelShown) detach(panel)
        hideCloseTarget()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = Ui.dp(this, value)

    private fun detach(view: View) {
        runCatching { wm.removeView(view) }
    }

    private fun usesMicrophone(): Boolean {
        val source = VoiceSettings.audioSource(this)
        return source == 1 || source == 2
    }

    private fun overlayParams(width: Int, height: Int, focusable: Boolean): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(240)
        }

    // ---------- Bubble ----------

    // Tap: opens the panel and hides the bubble. Drag: moves it. Drag down to the close zone: stops the service.
    private fun buildBubble() {
        val size = dp(58)
        bubbleParams = overlayParams(size, size, false)
        bubble = ImageView(this).apply {
            setImageResource(R.drawable.ic_logo)
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xE60B0F1E.toInt())
                setStroke(dp(2), 0xFF7C3AED.toInt())
            }
        }
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        bubble.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = bubbleParams.x
                    startY = bubbleParams.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - touchX).toInt()
                    val dy = (e.rawY - touchY).toInt()
                    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true
                    bubbleParams.x = startX + dx
                    bubbleParams.y = startY + dy
                    wm.updateViewLayout(bubble, bubbleParams)
                    if (moved) showCloseTarget()
                }
                MotionEvent.ACTION_UP -> {
                    val overClose = isOverCloseTarget()
                    hideCloseTarget()
                    if (overClose) stopSelf() else if (!moved) showPanel()
                }
                MotionEvent.ACTION_CANCEL -> hideCloseTarget()
            }
            true
        }
    }

    private fun showBubbleView() {
        wm.addView(bubble, bubbleParams)
        bubbleShown = true
    }

    private fun showCloseTarget() {
        if (closeTarget != null) return
        val size = dp(64)
        val params = overlayParams(size, size, false).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(40)
        }
        val target = ImageView(this).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(0xFFFFFFFF.toInt())
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFEF4444.toInt())
            }
        }
        closeTarget = target
        wm.addView(target, params)
    }

    private fun hideCloseTarget() {
        closeTarget?.let { detach(it) }
        closeTarget = null
    }

    private fun isOverCloseTarget(): Boolean {
        val center = bubbleParams.y + dp(29)
        return closeTarget != null && center > resources.displayMetrics.heightPixels - dp(200)
    }

    // ---------- Panel ----------

    private fun buildPanel() {
        panelText = TextView(this).apply { setLineSpacing(0f, 1.3f) }

        val title = TextView(this).apply {
            text = "Arabize · مباشر"
            textSize = 11f
            setTextColor(0xFF8C97B5.toInt())
            setPadding(0, 0, 0, dp(6))
        }
        val grip = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF7C3AED.toInt())
            }
        }

        // Double tap on the text area: hide the panel and show the bubble again.
        val gesture = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                hidePanel()
                return true
            }
        })
        val scroll = ScrollView(this).apply {
            addView(panelText)
            setOnTouchListener { _, e ->
                gesture.onTouchEvent(e)
                false
            }
        }

        // Drag the title to move the panel.
        var pStartX = 0
        var pStartY = 0
        var pTouchX = 0f
        var pTouchY = 0f
        title.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    pStartX = panelParams.x
                    pStartY = panelParams.y
                    pTouchX = e.rawX
                    pTouchY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    panelParams.x = pStartX + (e.rawX - pTouchX).toInt()
                    panelParams.y = pStartY + (e.rawY - pTouchY).toInt()
                    if (panelShown) wm.updateViewLayout(panel, panelParams)
                }
            }
            true
        }

        // Drag the grip at the bottom-right corner to resize the panel.
        var sW = 0
        var sH = 0
        var gX = 0f
        var gY = 0f
        grip.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sW = panelParams.width
                    sH = panelParams.height
                    gX = e.rawX
                    gY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    panelParams.width = (sW + (e.rawX - gX)).toInt()
                        .coerceIn(dp(180), resources.displayMetrics.widthPixels)
                    panelParams.height = (sH + (e.rawY - gY)).toInt()
                        .coerceIn(dp(120), resources.displayMetrics.heightPixels)
                    if (panelShown) wm.updateViewLayout(panel, panelParams)
                }
                MotionEvent.ACTION_UP -> {
                    val density = resources.displayMetrics.density
                    VoiceSettings.set(this, "panel_w", (panelParams.width / density).toInt())
                    VoiceSettings.set(this, "panel_h", (panelParams.height / density).toInt())
                }
            }
            true
        }

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
            addView(title)
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(
                LinearLayout(this@VoiceService).apply {
                    gravity = Gravity.END
                    addView(grip, LinearLayout.LayoutParams(dp(18), dp(18)))
                },
                LinearLayout.LayoutParams(-1, -2)
            )
        }
        panelParams = overlayParams(
            dp(VoiceSettings.panelWidthDp(this)),
            dp(VoiceSettings.panelHeightDp(this)),
            false
        )
        applyStyle()
    }

    private fun showPanel() {
        if (panelShown) return
        panelParams.x = bubbleParams.x
        panelParams.y = bubbleParams.y
        if (bubbleShown) detach(bubble)
        bubbleShown = false
        wm.addView(panel, panelParams)
        panelShown = true
    }

    private fun hidePanel() {
        if (!panelShown) return
        detach(panel)
        panelShown = false
        showBubbleView()
    }

    // Opacity, font size and text color apply immediately, including while the panel is open.
    private fun applyStyle() {
        val alpha = VoiceSettings.opacity(this) * 255 / 100
        panel.background = GradientDrawable().apply {
            setColor(Color.argb(alpha, 11, 15, 30))
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), 0x557C3AED)
        }
        panelText.textSize = VoiceSettings.fontSp(this).toFloat()
        panelText.setTextColor(VoiceSettings.textColor(this))
    }

    // ---------- Results ----------

    // Only the latest result is shown. The whole session is saved when listening stops.
    private fun appendResult(original: String, translated: String) {
        history.add(original to translated)
        if (history.size > 500) history.removeAt(0)
        val shown = when (VoiceSettings.displayMode(this)) {
            1 -> translated
            2 -> original
            else -> if (original.isEmpty()) translated else original + "\n" + translated
        }
        panelText.text = shown
        if (VoiceSettings.speakEnabled(this) && ttsReady && translated.isNotBlank()) {
            tts?.setLanguage(Locale.forLanguageTag(VoiceSettings.targetMl(this)))
            tts?.speak(translated, TextToSpeech.QUEUE_FLUSH, null, "arabize_tts")
        }
    }

    private fun saveTranscript() {
        if (history.isEmpty()) return
        val src = VoiceSettings.LANGUAGES[VoiceSettings.sourceIndex(this)].label
        val dst = VoiceSettings.LANGUAGES[VoiceSettings.targetIndex(this)].label
        val body = buildString {
            appendLine("Arabize Studio - voice session")
            appendLine("Listening: $src  |  Translation: $dst")
            appendLine()
            history.forEach { (original, translated) ->
                if (original.isNotEmpty()) appendLine("[$original]")
                appendLine(translated)
                appendLine()
            }
        }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "voice_$stamp.txt")
            put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Arabize")
        }
        val uri = contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray(Charsets.UTF_8)) }
    }

    // ---------- Speech and translation ----------

    // Speech is converted to text on the device with the Vosk model of the selected language.
    private fun startListening() {
        val lang = VoiceSettings.LANGUAGES[VoiceSettings.sourceIndex(this)].mlTag
        if (!VoskModels.isInstalled(this, lang)) {
            appendResult("", "نموذج الصوت لهذه اللغة غير مثبت. حمّله من إدارة نماذج الصوت.")
            return
        }
        listening = true
        val dir = VoskModels.dir(this, lang)
        Thread { runVosk(dir) }.start()
    }

    private fun runVosk(dir: File) {
        val model: Model
        try {
            model = Model(dir.absolutePath)
        } catch (e: Exception) {
            listening = false
            main.post { appendResult("", "تعذر تحميل النموذج: ${e.message ?: "خطأ"}") }
            return
        }
        val recognizer = Recognizer(model, SAMPLE_HZ.toFloat())
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, 4096)
        )
        val buffer = ByteArray(4096)
        try {
            record.startRecording()
            while (listening) {
                val n = record.read(buffer, 0, buffer.size)
                if (n > 0 && recognizer.acceptWaveForm(buffer, n)) {
                    val text = JSONObject(recognizer.result).optString("text")
                    if (text.isNotBlank()) main.post { translateAndShow(text) }
                }
            }
        } catch (e: Exception) {
            main.post { appendResult("", "خطأ في التسجيل: ${e.message ?: "خطأ"}") }
        } finally {
            runCatching { record.stop() }
            record.release()
            recognizer.close()
            model.close()
        }
    }

    // Translation runs on a background thread; the result returns to the main thread.
    private fun translateAndShow(original: String) {
        val src = VoiceSettings.sourceMl(this)
        val dst = VoiceSettings.targetMl(this)
        if (src == dst) {
            appendResult(original, original)
            return
        }
        val key = "$src>$dst"
        if (key != pairKey || translator == null) {
            translator?.close()
            translator = Translation.getClient(
                TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build()
            )
            pairKey = key
        }
        val t = translator ?: return
        Thread {
            try {
                Tasks.await(t.downloadModelIfNeeded(DownloadConditions.Builder().build()))
                val out = Tasks.await(t.translate(original))
                main.post { appendResult(original, out) }
            } catch (e: Exception) {
                main.post { appendResult(original, "تعذرت الترجمة: ${e.message ?: "خطأ غير معروف"}") }
            }
        }.start()
    }
}
