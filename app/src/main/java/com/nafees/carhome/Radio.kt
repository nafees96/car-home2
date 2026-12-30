package com.nafees.carhome

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

/** Internet radio. Phones have no built-in FM tuner we can control, so streams are played here. */
object Radio {
    class Station(val name: String, val url: String)

    private var mp: MediaPlayer? = null
    @Volatile var current: Station? = null
    @Volatile var state = "stopped"   // stopped, loading, playing, error

    private val defaults = listOf(
        Station("SomaFM Groove Salad", "https://ice1.somafm.com/groovesalad-128-mp3"),
        Station("SomaFM Secret Agent", "https://ice1.somafm.com/secretagent-128-mp3"),
        Station("SomaFM Defcon", "https://ice1.somafm.com/defcon-128-mp3")
    )

    fun stations(c: Context): MutableList<Station> {
        val raw = Prefs.get(c).getString("radio_list", null) ?: return defaults.toMutableList()
        val out = ArrayList<Station>()
        try {
            val a = JSONArray(raw)
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); out.add(Station(o.getString("n"), o.getString("u"))) }
        } catch (e: Exception) { return defaults.toMutableList() }
        return out
    }

    fun save(c: Context, l: List<Station>) {
        val a = JSONArray()
        for (s in l) a.put(JSONObject().put("n", s.name).put("u", s.url))
        Prefs.get(c).edit().putString("radio_list", a.toString()).apply()
    }

    fun play(s: Station) {
        stop()
        current = s
        state = "loading"
        try {
            val p = MediaPlayer()
            p.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build())
            p.setDataSource(s.url)
            p.setOnPreparedListener { it.start(); state = "playing" }
            p.setOnErrorListener { _, _, _ -> state = "error"; true }
            p.prepareAsync()
            mp = p
        } catch (e: Exception) { state = "error" }
    }

    fun stop() {
        try { mp?.stop() } catch (e: Exception) { }
        try { mp?.release() } catch (e: Exception) { }
        mp = null
        state = "stopped"
    }
}

class RadioActivity : BaseActivity() {
    override val screenTitle = "Radio"
    private lateinit var list: LinearLayout
    private lateinit var now: TextView
    private lateinit var sub: TextView
    private lateinit var stopBtn: TextView

    private fun fmApp(): String? {
        for (p in listOf("com.huawei.android.FMRadio", "com.sec.android.app.fm", "com.android.fmradio", "com.mediatek.fmradio", "com.caf.fmradio", "com.motorola.fmplayer", "com.oneplus.fmradio")) {
            if (isInstalled(p)) return p
        }
        return null
    }

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setPadding(dp(12), dp(6), dp(12), dp(6))

        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.gravity = Gravity.CENTER
        left.background = roundBg(pal.card, 22)
        left.setPadding(dp(16), dp(16), dp(16), dp(16))
        left.addView(label("\uD83D\uDCFB", 54f, pal.text).also { it.gravity = Gravity.CENTER })
        now = label("Pick a station", 22f, pal.text, true)
        now.gravity = Gravity.CENTER
        now.maxLines = 2
        sub = label("", 14f, pal.sub)
        sub.gravity = Gravity.CENTER
        left.addView(now)
        left.addView(sub)
        stopBtn = label("Stop", 18f, if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt(), true)
        stopBtn.gravity = Gravity.CENTER
        stopBtn.background = roundBg(pal.accent, 26)
        stopBtn.setOnClickListener { Radio.stop() }
        stopBtn.pressScale()
        left.addView(stopBtn, LinearLayout.LayoutParams(dp(160), dp(52)).also { it.topMargin = dp(16) })
        val fm = label("Open FM radio app", 14f, pal.text, true)
        fm.gravity = Gravity.CENTER
        fm.background = roundBg(if (pal.dark) 0x30FFFFFF else 0x22000000, 20)
        fm.setOnClickListener {
            val p = fmApp()
            if (p != null) launchPackage(p) else AlertDialog.Builder(this).setTitle("No FM tuner app found").setMessage("This phone has no FM radio app. Most phones have no FM tuner at all, so use the internet stations on the right, or add your own station with a stream link.").setPositiveButton("OK", null).show()
        }
        fm.pressScale()
        left.addView(fm, LinearLayout.LayoutParams(dp(200), dp(40)).also { it.topMargin = dp(12) })
        root.addView(left, LinearLayout.LayoutParams(0, -1, 1f))

        val right = LinearLayout(this)
        right.orientation = LinearLayout.VERTICAL
        right.setPadding(dp(12), 0, 0, 0)
        val sv = ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        sv.addView(list)
        right.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        val add = label("+ Add station", 16f, pal.text, true)
        add.gravity = Gravity.CENTER
        add.background = roundBg(pal.card, 18)
        add.setOnClickListener { addDialog() }
        add.pressScale()
        right.addView(add, LinearLayout.LayoutParams(-1, dp(46)).also { it.topMargin = dp(6) })
        root.addView(right, LinearLayout.LayoutParams(0, -1, 1.3f))
        render()
        return root
    }

    private fun render() {
        list.removeAllViews()
        val all = Radio.stations(this)
        for ((i, s) in all.withIndex()) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = roundBg(if (Radio.current?.url == s.url) pal.accent and 0x00FFFFFF or 0x55000000 else pal.card, 16)
            row.setPadding(dp(14), 0, dp(8), 0)
            row.addView(label(s.name, 17f, pal.text, true), LinearLayout.LayoutParams(0, -2, 1f))
            val x = label("\u2715", 16f, pal.sub, true)
            x.gravity = Gravity.CENTER
            x.setOnClickListener { all.removeAt(i); Radio.save(this, all); render() }
            row.addView(x, LinearLayout.LayoutParams(dp(40), dp(40)))
            row.setOnClickListener { Radio.play(s); render() }
            row.pressScale()
            list.addView(row, LinearLayout.LayoutParams(-1, dp(54)).also { it.bottomMargin = dp(6) })
        }
    }

    private fun addDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val n = EditText(this); n.hint = "Station name"
        val u = EditText(this); u.hint = "Stream link (http://...mp3 or .aac)"
        box.addView(n); box.addView(u)
        AlertDialog.Builder(this).setTitle("Add a station").setView(box).setPositiveButton("Add") { _, _ ->
            val nm = n.text.toString().trim(); val ur = u.text.toString().trim()
            if (nm.isNotEmpty() && ur.startsWith("http")) {
                val l = Radio.stations(this); l.add(Radio.Station(nm, ur)); Radio.save(this, l); render()
            } else toast("Need a name and a link starting with http")
        }.setNegativeButton("Cancel", null).show()
    }

    private val tick = object : Runnable {
        override fun run() {
            val c = Radio.current
            now.text = c?.name ?: "Pick a station"
            sub.text = when (Radio.state) { "loading" -> "Connecting\u2026"; "playing" -> "Playing"; "error" -> "Could not play this station"; else -> "" }
            stopBtn.visibility = if (Radio.state == "stopped") View.GONE else View.VISIBLE
            ui.postDelayed(this, 700)
        }
    }

    override fun onResume() { super.onResume(); ui.post(tick) }
}
