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

class VoiceService : Service() {

    companion object {
        const val CHANNEL_ID = "voice_translation"
        const val NOTIF_ID = 41
        const val ACTION_STOP = "com.alstath.arabize.STOP_VOICE"
        @Volatile var running = false
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var bubble: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panel: LinearLayout? = null
    private var panelText: TextView? = null
    private var panelShown = false
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var translator: Translator? = null
    private var pairKey = ""
    private val history = mutableListOf<Pair<String, String>>()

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
            .setContentText("يستمع التطبيق ويترجم الصوت فوق التطبيقات")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopIntent)
            .build()
        startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubble == null) showBubble()
        if (!listening) startListening()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        saveTranscript()
        listening = false
        main.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        translator?.close()
        VoiceSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        bubble?.let { runCatching { wm.removeView(it) } }
        if (panelShown) panel?.let { runCatching { wm.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    private fun dp(value: Int): Int = Ui.dp(this, value)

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

    // Floating bubble with the app logo. Drag it anywhere; tap to show or hide the panel.
    private fun showBubble() {
        val size = dp(58)
        val params = overlayParams(size, size, false)
        val icon = ImageView(this).apply {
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
        icon.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - touchX).toInt()
                    val dy = (e.rawY - touchY).toInt()
                    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    wm.updateViewLayout(icon, params)
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                }
            }
            true
        }
        wm.addView(icon, params)
        bubble = icon
        bubbleParams = params
    }

    private fun buildPanel() {
        val text = TextView(this).apply { setLineSpacing(0f, 1.3f) }
        val header = TextView(this).apply {
            this.text = "التعريب الصوتي · مباشر"
            textSize = 12f
            setTextColor(0xFF8C97B5.toInt())
        }
        val scroll = ScrollView(this).apply { addView(text) }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(header)
            addView(scroll, LinearLayout.LayoutParams(-1, dp(190)))
        }
        panelText = text
        applyStyle()
    }

    // Opacity, font size and text color apply immediately, including while the panel is open.
    private fun applyStyle() {
        val p = panel ?: return
        val alpha = VoiceSettings.opacity(this) * 255 / 100
        p.background = GradientDrawable().apply {
            setColor(Color.argb(alpha, 11, 15, 30))
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), 0x557C3AED)
        }
        panelText?.apply {
            textSize = VoiceSettings.fontSp(this@VoiceService).toFloat()
            setTextColor(VoiceSettings.textColor(this@VoiceService))
        }
    }

    private fun togglePanel() {
        val p = panel ?: return
        if (panelShown) {
            wm.removeView(p)
            panelShown = false
            return
        }
        val b = bubbleParams ?: return
        val lp = overlayParams(if (VoiceSettings.horizontal(this)) dp(560) else dp(300), WindowManager.LayoutParams.WRAP_CONTENT, false)
        lp.x = b.x
        lp.y = b.y + dp(66)
        wm.addView(p, lp)
        panelShown = true
    }

    // Only the latest result is shown; the full session is saved when listening stops.
    private fun appendResult(original: String, translated: String) {
        history.add(original to translated)
        if (history.size > 500) history.removeAt(0)
        val shown = when (VoiceSettings.displayMode(this)) {
            1 -> translated
            2 -> original
            else -> if (original.isEmpty()) translated else original + "\n" + translated
        }
        panelText?.text = shown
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

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            appendResult("", "التعرف على الكلام غير متوفر على هذا الجهاز")
            return
        }
        listening = true
        val rec = SpeechRecognizer.createSpeechRecognizer(this)
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) translateAndShow(text)
                restartSoon()
            }
            override fun onError(error: Int) = restartSoon()
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer = rec
        listen()
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, VoiceSettings.sourceSpeech(this@VoiceService))
        }
        recognizer?.startListening(intent)
    }

    private fun restartSoon() {
        main.postDelayed({ if (listening) listen() }, 350)
    }

    // Translation runs on a background thread; the result is posted back to the main thread.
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
