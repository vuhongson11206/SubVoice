package com.subvoice
import android.accessibilityservice.AccessibilityService
import android.graphics.*
import android.media.*
import android.os.*
import android.speech.tts.*
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import com.google.mlkit.nl.translate.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.*
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class SubService : AccessibilityService() {
    private val ui = Handler(Looper.getMainLooper())
    private var speaker: Speaker? = null
    private var lang = ""
    private var ocr: TextRecognizer? = null
    private var translator: Translator? = null
    private var overlay: TextView? = null
    private var last = ""
    private var busy = false
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()

    private val tick = object : Runnable {
        override fun run() {
            if (prefs().getBoolean("run", false)) scan() else hide()
            ui.postDelayed(this, prefs().getInt("interval", 600).toLong())
        }
    }

    override fun onServiceConnected() {
        speaker = Speaker(this) { show(it) }
        ui.post(tick)
    }

    private fun setup() {
        val src = prefs().getString("src", "en")!!
        if (src == lang) return
        lang = src
        ocr?.close(); translator?.close()
        ocr = TextRecognition.getClient(when (src) {
            "zh" -> ChineseTextRecognizerOptions.Builder().build()
            "ja" -> JapaneseTextRecognizerOptions.Builder().build()
            "ko" -> KoreanTextRecognizerOptions.Builder().build()
            else -> TextRecognizerOptions.DEFAULT_OPTIONS
        })
        translator = Translation.getClient(TranslatorOptions.Builder()
            .setSourceLanguage(src).setTargetLanguage("vi").build())
        translator!!.downloadModelIfNeeded().addOnFailureListener { lang = ""; show("Model: ${it.message}") }
    }

    private fun scan() {
        if (busy) return
        setup()
        busy = true
        val topPct = prefs().getInt("top", 70)
        val heightPct = prefs().getInt("height", 20)
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(r: ScreenshotResult) {
                try {
                    val hw = Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)
                    val full = hw?.copy(Bitmap.Config.ARGB_8888, false)
                    r.hardwareBuffer.close()
                    val y = (full?.height ?: 0) * topPct / 100
                    val h = minOf((full?.height ?: 0) * heightPct / 100, (full?.height ?: 0) - y)
                    val client = ocr
                    if (full == null || client == null || h <= 0) { ui.post { busy = false }; return }
                    var crop = Bitmap.createBitmap(full, 0, y, full.width, h)
                    if (crop.width > 960) crop = Bitmap.createScaledBitmap(crop, 960, maxOf(32, h * 960 / full.width), true)
                    client.process(InputImage.fromBitmap(crop, 0))
                        .addOnSuccessListener { handle(it.text) }
                        .addOnCompleteListener { busy = false }
                } catch (e: Exception) {
                    ui.post { busy = false; show("OCR: ${e.message}") }
                }
            }
            override fun onFailure(code: Int) { ui.post { busy = false } }
        })
    }

    private fun handle(raw: String) {
        val text = raw.replace('\n', ' ').trim()
        val key = text.lowercase().filter { it.isLetterOrDigit() }
        if (key.length < 2) { last = ""; return }
        if (similar(key, last)) return
        last = key
        translator?.translate(text)?.addOnSuccessListener { read(it) }?.addOnFailureListener { show("Dịch lỗi: ${it.message}") }
    }

    private fun similar(a: String, b: String): Boolean {
        if (b.isEmpty()) return false
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1); next[0] = i + 1
            for (j in b.indices) next[j + 1] = minOf(next[j] + 1, row[j + 1] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
            row = next
        }
        return row[b.length] <= maxOf(a.length, b.length) * 0.15
    }

    private fun read(vi: String) {
        if (!prefs().getBoolean("run", false)) return
        show(vi)
        if (tts?.isSpeaking != true) pending = 0
        speaker?.say(vi)
    }

    private val clear = Runnable { hide() }

    private fun show(s: String) {
        val wm = getSystemService(WindowManager::class.java)
        hide()
        val view = TextView(this).apply {
            text = s; textSize = 20f; maxLines = 3; gravity = Gravity.CENTER
            setTextColor(Color.YELLOW); setBackgroundColor(0xCC000000.toInt()); setPadding(24, 8, 24, 8)
        }
        val low = prefs().getInt("top", 70) + prefs().getInt("height", 20) <= 85
        val lp = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT)
        lp.gravity = (if (low) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
        wm.addView(view, lp); overlay = view
        ui.postDelayed(clear, 5000)
    }

    private fun hide() {
        ui.removeCallbacks(clear)
        overlay?.let { getSystemService(WindowManager::class.java).removeView(it) }
        overlay = null
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_MENU) return false
        if (e.action == KeyEvent.ACTION_UP) {
            val on = !prefs().getBoolean("run", false)
            prefs().edit().putBoolean("run", on).apply()
            if (!on) speaker?.stop()
            show(if (on) "SubVoice: ON" else "SubVoice: OFF")
        }
        return true
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { ui.removeCallbacksAndMessages(null); hide(); worker.shutdown(); speaker?.close(); super.onDestroy() }
}
