package com.subvoice
import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale

fun Context.prefs() = getSharedPreferences("p", Context.MODE_PRIVATE)

fun Context.localized(): Context {
    val l = prefs().getString("lang", "system")!!
    if (l == "system") return this
    val c = android.content.res.Configuration(resources.configuration)
    c.setLocale(Locale(l))
    return createConfigurationContext(c)
}

fun newTts(c: Context, ready: (TextToSpeech) -> Unit): TextToSpeech {
    val sherpa = "com.k2fsa.sherpa.onnx.tts.engine"
    val found = c.packageManager.queryIntentServices(
        android.content.Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0
    ).any { it.serviceInfo.packageName == sherpa }
    lateinit var t: TextToSpeech
    t = TextToSpeech(c, { if (it == TextToSpeech.SUCCESS) ready(t) }, if (found) sherpa else null)
    return t
}

fun TextToSpeech.say(c: Context, text: String, boost: Float, mode: Int): Boolean {
    val p = c.prefs()
    if (setLanguage(Locale("vi", "VN")) < TextToSpeech.LANG_AVAILABLE) return false
    setSpeechRate(p.getInt("speed", 110) / 100f * boost)
    setPitch(p.getInt("pitch", 100) / 100f)
    val b = Bundle()
    b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, p.getInt("volume", 100) / 100f)
    speak(text, mode, b, System.nanoTime().toString())
    return true
}
