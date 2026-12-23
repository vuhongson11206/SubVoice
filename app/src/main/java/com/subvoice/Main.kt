package com.subvoice
import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.widget.*

class Main : Activity() {
    private var speaker: Speaker? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        intent.getStringExtra("key")?.let { prefs().edit().putString("key", it.trim()).apply() }
        intent.getStringExtra("region")?.let { prefs().edit().putString("region", it.trim()).apply() }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 32, 48, 32) }
        fun <T : Any> option(key: String, label: Int, values: List<T>, def: T, after: () -> Unit = {}) {
            val b = Button(this)
            fun current(): String = prefs().all[key]?.toString() ?: def.toString()
            fun show() { b.text = "${getString(label)}: ${current()}" }
            b.setOnClickListener {
                val next = values[(values.indexOfFirst { it.toString() == current() } + 1) % values.size]
                prefs().edit().apply {
                    when (next) {
                        is Int -> putInt(key, next)
                        is Boolean -> putBoolean(key, next)
                        else -> putString(key, next.toString())
                    }
                }.apply()
                show(); after()
            }
            show(); box.addView(b)
        }
        option("run", R.string.run, listOf(false, true), false)
        option("src", R.string.src, listOf("en", "zh", "ja", "ko"), "en")
        option("top", R.string.top, listOf(10, 55, 60, 65, 70, 75, 80, 85), 70)
        option("height", R.string.height, listOf(10, 15, 20, 25), 20)
        option("interval", R.string.interval, listOf(400, 600, 900, 1200), 600)
        option("provider", R.string.provider, listOf("azure", "system"), "azure")
        option("voice", R.string.voice, listOf("HoaiMy", "NamMinh"), "HoaiMy")
        option("speed", R.string.speed, listOf(90, 100, 110, 125, 140, 160), 110)
        option("pitch", R.string.pitch, listOf(80, 90, 100, 110, 120), 100)
        option("volume", R.string.volume, listOf(40, 60, 80, 100), 100)
        option("duck", R.string.duck, listOf(true, false), true)
        option("lang", R.string.lang, listOf("system", "vi", "en"), "system") { recreate() }
        box.addView(Button(this).apply {
            setText(R.string.test)
            setOnClickListener {
                speaker?.say(getString(R.string.sample))
            }
        })
        setContentView(ScrollView(this).apply { addView(box) })
        speaker = Speaker(this) { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
    }

    override fun onDestroy() { speaker?.close(); super.onDestroy() }
}
