package com.subvoice
import android.content.Context
import android.media.*
import android.os.*
import android.speech.tts.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Azure online voice, one line at a time; falls back to the system TTS on any error. Call from the main thread. */
class Speaker(private val c: Context, private val error: (String) -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    private val net = Executors.newSingleThreadExecutor()
    private val audio = c.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).build()
    private var player: MediaPlayer? = null
    private var waiting: String? = null
    private var busy = false
    private var generation = 0
    private var tts: TextToSpeech = create()

    private fun create(): TextToSpeech = newTts(c) { t ->
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { ui.post { next() } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { ui.post { next() } }
        })
    }

    /** Only the newest waiting line is kept, so speech never falls far behind. */
    fun say(text: String) {
        if (busy) { waiting = text; return }
        start(text, 1f)
    }

    private fun start(text: String, boost: Float) {
        busy = true
        if (c.prefs().getBoolean("duck", true)) audio.requestAudioFocus(focus)
        val p = c.prefs()
        val key = p.getString("key", "")!!
        if (p.getString("provider", "azure") != "azure" || key.isEmpty()) { local(text, boost); return }
        val id = generation
        val region = p.getString("region", "southeastasia")!!
        val voice = "vi-VN-" + p.getString("voice", "HoaiMy") + "Neural"
        val rate = (p.getInt("speed", 110) * boost).toInt() - 100
        val pitch = p.getInt("pitch", 100) - 100
        net.execute {
            try {
                val safe = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                val ssml = "<speak version='1.0' xml:lang='vi-VN'><voice name='$voice'>" +
                    "<prosody rate='${"%+d".format(rate)}%' pitch='${"%+d".format(pitch)}%'>$safe</prosody></voice></speak>"
                val h = URL("https://$region.tts.speech.microsoft.com/cognitiveservices/v1").openConnection() as HttpURLConnection
                h.connectTimeout = 4000; h.readTimeout = 6000; h.doOutput = true
                h.setRequestProperty("Ocp-Apim-Subscription-Key", key)
                h.setRequestProperty("Content-Type", "application/ssml+xml")
                h.setRequestProperty("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
                h.setRequestProperty("User-Agent", "SubVoice")
                h.outputStream.use { it.write(ssml.toByteArray()) }
                if (h.responseCode != 200) throw Exception("Azure HTTP ${h.responseCode}")
                val f = File(c.cacheDir, "line.mp3")
                h.inputStream.use { i -> f.outputStream().use { i.copyTo(it) } }
                ui.post { if (id == generation) play(f, text, boost) }
            } catch (e: Exception) {
                ui.post { if (id == generation) { error(e.message ?: "network"); local(text, boost) } }
            }
        }
    }

    private fun play(f: File, text: String, boost: Float) {
        try {
            val v = c.prefs().getInt("volume", 100) / 100f
            player = MediaPlayer().apply {
                setDataSource(f.path)
                setOnCompletionListener { next() }
                setOnErrorListener { _, _, _ -> next(); true }
                prepare(); setVolume(v, v); start()
            }
        } catch (e: Exception) { local(text, boost) }
    }

    private fun local(text: String, boost: Float) {
        if (tts.say(c, text, boost, TextToSpeech.QUEUE_FLUSH)) return
        error(c.localized().getString(R.string.novoice))
        tts.shutdown(); tts = create()
        next()
    }

    private fun next() {
        player?.release(); player = null
        busy = false
        val t = waiting; waiting = null
        if (t != null) start(t, 1.3f) else audio.abandonAudioFocusRequest(focus)
    }

    fun stop() { generation++; waiting = null; tts.stop(); next() }
    fun close() { stop(); net.shutdown(); tts.shutdown() }
}
