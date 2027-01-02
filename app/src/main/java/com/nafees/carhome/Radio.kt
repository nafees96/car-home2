package com.nafees.carhome

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.PowerManager
import java.net.HttpURLConnection
import java.net.URL
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

/** Internet radio. Phones have no FM tuner we can use, so stations are played from the internet.
 *  The two presets (91.3 VOC and 94.5 Kfm) find their own live stream, remember it, and reconnect by themselves if it drops. */
object Radio {
    class Station(val name: String, val url: String, val query: String = "", val freq: String = "")

    private var mp: MediaPlayer? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var retries = 0
    private var gen = 0
    private var appCtx: Context? = null
    @Volatile var current: Station? = null
    @Volatile var state = "stopped"   // stopped, loading, playing, error
    @Volatile var note = ""

    val presets = listOf(
        Station("Voice of the Cape", "", "voice of the cape", "91.3"),
        Station("Kfm", "", "kfm", "94.5")
    )

    private val defaults = presets + listOf(
        Station("SomaFM Groove Salad", "https://ice1.somafm.com/groovesalad-128-mp3"),
        Station("SomaFM Secret Agent", "https://ice1.somafm.com/secretagent-128-mp3")
    )

    fun stations(c: Context): MutableList<Station> {
        val raw = Prefs.get(c).getString("radio_list", null) ?: return defaults.toMutableList()
        val out = ArrayList<Station>()
        try {
            val a = JSONArray(raw)
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); out.add(Station(o.getString("n"), o.optString("u"), o.optString("q"), o.optString("f"))) }
        } catch (e: Exception) { return defaults.toMutableList() }
        for ((i, p) in presets.withIndex()) if (out.none { it.query == p.query }) out.add(i.coerceAtMost(out.size), p)
        return out
    }

    fun save(c: Context, l: List<Station>) {
        val a = JSONArray()
        for (s in l) a.put(JSONObject().put("n", s.name).put("u", s.url).put("q", s.query).put("f", s.freq))
        Prefs.get(c).edit().putString("radio_list", a.toString()).apply()
    }

    /** Looks the live stream up in the open Radio Browser directory (Cape Town stations first). */
    private fun lookup(q: String, freq: String): String? {
        val key = Uri.encode(q)
        for (host in listOf("de1", "nl1", "at1", "fi1")) {
            try {
                val u = URL("https://$host.api.radio-browser.info/json/stations/search?name=$key&country=South%20Africa&hidebroken=true&order=clickcount&reverse=true&limit=25")
                val h = u.openConnection() as HttpURLConnection
                h.connectTimeout = 5000; h.readTimeout = 7000
                h.setRequestProperty("User-Agent", "CarHome/1.0")
                val text = h.inputStream.bufferedReader().readText()
                h.disconnect()
                val arr = JSONArray(text)
                var best: String? = null
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val nm = o.optString("name").lowercase()
                    val url = o.optString("url_resolved").ifBlank { o.optString("url") }
                    if (!url.startsWith("http") || o.optInt("lastcheckok", 1) != 1) continue
                    val nameOk = nm.contains(q)
                    if (!nameOk) continue
                    if (nm.contains(freq) || best == null) best = url
                    if (nm.contains(freq)) break
                }
                if (best != null) return best
            } catch (e: Exception) { /* try the next server */ }
        }
        return null
    }

    fun favs(c: Context): Set<String> = Prefs.get(c).getStringSet("radio_fav", emptySet()) ?: emptySet()

    fun toggleFav(c: Context, s: Station): Boolean {
        val f = favs(c).toMutableSet()
        val key = s.name.lowercase()
        val on = if (key in f) { f.remove(key); false } else { f.add(key); true }
        Prefs.get(c).edit().putStringSet("radio_fav", f).apply()
        return on
    }

    private fun search(q: String): JSONArray? {
        for (host in listOf("de1", "nl1", "at1", "fi1")) {
            try {
                val h = URL("https://$host.api.radio-browser.info/json/stations/search?$q").openConnection() as HttpURLConnection
                h.connectTimeout = 5000; h.readTimeout = 9000
                h.setRequestProperty("User-Agent", "CarHome/1.0")
                val t = h.inputStream.bufferedReader().readText()
                h.disconnect()
                return JSONArray(t)
            } catch (e: Exception) { /* next server */ }
        }
        return null
    }

    /** Adds every Western Cape station it can find to the saved list. Stations already saved, and ones you added, are kept. Returns the new total, or -1 with no internet. */
    fun refreshCape(c: Context): Int {
        val all = stations(c)
        var got = false
        fun take(a: JSONArray?) {
            if (a == null) return
            got = true
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val nm = o.optString("name").trim()
                val url = o.optString("url_resolved").ifBlank { o.optString("url") }
                if (nm.isEmpty() || !url.startsWith("http") || o.optInt("lastcheckok", 1) != 1) continue
                if (all.any { it.name.equals(nm, true) || it.url == url }) continue
                all.add(Station(nm, url, "", Regex("(8[7-9]|9\\d|10[0-8])\\.\\d").find(nm)?.value ?: ""))
            }
        }
        take(search("country=South%20Africa&state=Western%20Cape&hidebroken=true&order=name&limit=500"))
        for (q in listOf("cape", "good hope", "bush radio", "smile 90.4", "fine music", "helderberg", "tygerberg", "heart 104.9", "radio atlantis", "bokradio"))
            take(search("name=" + Uri.encode(q) + "&country=South%20Africa&hidebroken=true&order=clickcount&reverse=true&limit=15"))
        if (!got) return -1
        save(c, all)
        Prefs.get(c).edit().putBoolean("radio_cape_done", true).apply()
        return all.size
    }

    /** Moves to the next or previous station (favourites first, otherwise all). */
    fun step(c: Context, d: Int) {
        val all = stations(c)
        val f = favs(c)
        val l = all.filter { it.name.lowercase() in f }.ifEmpty { all }
        val i = l.indexOfFirst { it.name == current?.name }
        play(c, l[((if (i < 0) 0 else i) + d + l.size) % l.size])
    }

    fun play(c: Context, s: Station) {
        appCtx = c.applicationContext
        stopPlayer()
        gen++
        current = s
        retries = 0
        state = "loading"
        note = ""
        try {
            val i = Intent(c, RadioService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        } catch (e: Exception) { /* plays without the notification */ }
        start(gen, false)
    }

    private fun resolveUrl(c: Context, s: Station, force: Boolean): String? {
        if (s.url.isNotBlank()) return s.url
        val pref = Prefs.get(c)
        val k = "radio_res_" + s.query
        if (!force) pref.getString(k, null)?.let { return it }
        val u = lookup(s.query, s.freq)
        if (u != null) pref.edit().putString(k, u).apply()
        return u ?: pref.getString(k, null)
    }

    private fun start(g: Int, refresh: Boolean) {
        val c = appCtx ?: return
        val s = current ?: return
        state = "loading"
        Thread {
            val url = resolveUrl(c, s, refresh)
            main.post {
                if (g != gen) return@post
                if (url == null) { fail(g, "Could not find the stream. Check the internet") ; return@post }
                try {
                    val p = MediaPlayer()
                    p.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build())
                    p.setWakeMode(c, PowerManager.PARTIAL_WAKE_LOCK)
                    p.setDataSource(url)
                    p.setOnPreparedListener { it.start(); state = "playing"; note = ""; retries = 0 }
                    p.setOnErrorListener { _, _, _ -> fail(g, "Connection lost"); true }
                    p.setOnCompletionListener { fail(g, "Stream ended") }
                    p.prepareAsync()
                    mp = p
                } catch (e: Exception) { fail(g, "Could not play") }
            }
        }.start()
    }

    /** Drops the broken connection and tries again, looking the stream up afresh after the second failure. */
    private fun fail(g: Int, why: String) {
        if (g != gen) return
        stopPlayer()
        if (retries >= 8) { state = "error"; note = why + ". Tap the station to try again"; return }
        retries++
        state = "loading"
        note = "$why, reconnecting ($retries)"
        val wait = (2000L * retries).coerceAtMost(10000L)
        main.postDelayed({ if (g == gen) start(g, retries >= 2) }, wait)
    }

    private fun stopPlayer() {
        try { mp?.stop() } catch (e: Exception) { /* not started */ }
        try { mp?.release() } catch (e: Exception) { /* already gone */ }
        mp = null
    }

    fun stop() {
        gen++
        stopPlayer()
        state = "stopped"
        note = ""
        try { appCtx?.stopService(Intent(appCtx, RadioService::class.java)) } catch (e: Exception) { /* not running */ }
    }
}

/** Keeps the radio alive in the background and shows a stop button in the notification. */
class RadioService : android.app.Service() {
    override fun onBind(i: Intent?): android.os.IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "stop") { Radio.stop(); stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(android.app.NotificationChannel("radio", "Radio", android.app.NotificationManager.IMPORTANCE_LOW))
        val stop = android.app.PendingIntent.getService(this, 1, Intent(this, RadioService::class.java).setAction("stop"), android.app.PendingIntent.FLAG_IMMUTABLE)
        val b = if (android.os.Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(this, "radio") else android.app.Notification.Builder(this)
        val n = b.setContentTitle("Radio: " + (Radio.current?.let { (if (it.freq.isNotEmpty()) it.freq + " " else "") + it.name } ?: ""))
            .setSmallIcon(android.R.drawable.ic_media_play)
            .addAction(android.app.Notification.Action.Builder(null, "Stop", stop).build()).build()
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(79, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(79, n)
        } catch (e: Exception) { /* keep playing without it */ }
        return START_NOT_STICKY
    }
}

class RadioActivity : BaseActivity() {
    override val screenTitle = "Radio"
    private lateinit var list: LinearLayout
    private lateinit var now: TextView
    private lateinit var sub: TextView
    private lateinit var stopBtn: TextView
    private lateinit var favTab: TextView
    private lateinit var capeBtn: TextView
    private var onlyFav = false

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
        stopBtn.setOnClickListener { Radio.stop(); render() }
        stopBtn.pressScale()
        left.addView(stopBtn, LinearLayout.LayoutParams(dp(160), dp(52)).also { it.topMargin = dp(16) })
        val pr = LinearLayout(this)
        pr.orientation = LinearLayout.HORIZONTAL
        pr.gravity = Gravity.CENTER
        for (p in Radio.presets) {
            val t = label(p.freq + "\n" + (if (p.query == "kfm") "Kfm" else "VOC"), 22f, pal.text, true)
            t.gravity = Gravity.CENTER
            t.background = roundBg(pal.accent and 0x00FFFFFF or 0x55000000, 20)
            t.setOnClickListener { Radio.play(this, p); render() }
            t.pressScale()
            pr.addView(t, LinearLayout.LayoutParams(dp(110), dp(76)).also { it.setMargins(dp(6), 0, dp(6), 0) })
        }
        left.addView(pr, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = dp(12) })
        val tools = LinearLayout(this)
        tools.orientation = LinearLayout.HORIZONTAL
        tools.gravity = Gravity.CENTER
        favTab = label("\u2605 Favourites", 14f, pal.text, true)
        favTab.gravity = Gravity.CENTER
        favTab.setOnClickListener { onlyFav = !onlyFav; render() }
        favTab.pressScale()
        tools.addView(favTab, LinearLayout.LayoutParams(dp(130), dp(38)).also { it.setMargins(dp(4), 0, dp(4), 0) })
        capeBtn = label("Update Cape stations", 14f, pal.text, true)
        capeBtn.gravity = Gravity.CENTER
        capeBtn.setOnClickListener { updateCape() }
        capeBtn.pressScale()
        tools.addView(capeBtn, LinearLayout.LayoutParams(dp(170), dp(38)).also { it.setMargins(dp(4), 0, dp(4), 0) })
        left.addView(tools, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = dp(10) })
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

    private fun updateCape() {
        toast("Finding Western Cape stations\u2026")
        Thread {
            val n = Radio.refreshCape(this)
            runOnUiThread { if (n < 0) toast("No internet, try again") else toast("$n stations saved"); render() }
        }.start()
    }

    private fun render() {
        list.removeAllViews()
        val all = Radio.stations(this)
        val f = Radio.favs(this)
        favTab.text = if (onlyFav) "Show all" else "\u2605 Favourites"
        favTab.background = roundBg(if (onlyFav) pal.accent and 0x00FFFFFF or 0x66000000 else (if (pal.dark) 0x30FFFFFF else 0x22000000), 19)
        capeBtn.background = roundBg(if (pal.dark) 0x30FFFFFF else 0x22000000, 19)
        val shown = all.filter { !onlyFav || it.name.lowercase() in f }
            .sortedWith(compareByDescending<Radio.Station> { it.name.lowercase() in f }.thenBy { Radio.presets.indexOfFirst { p -> p.query == it.query && it.query.isNotEmpty() }.let { i -> if (i < 0) 99 else i } })
        if (shown.isEmpty()) list.addView(label(if (onlyFav) "No favourites yet. Tap the star next to a station." else "No stations", 15f, pal.sub))
        for (s in shown) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = roundBg(if (Radio.current?.name == s.name) pal.accent and 0x00FFFFFF or 0x55000000 else pal.card, 16)
            row.setPadding(dp(14), 0, dp(4), 0)
            row.addView(label((if (s.freq.isNotEmpty()) s.freq + "  " else "") + s.name, 17f, pal.text, true), LinearLayout.LayoutParams(0, -2, 1f))
            val isFav = s.name.lowercase() in f
            val st = label(if (isFav) "\u2605" else "\u2606", 22f, if (isFav) pal.accent else pal.sub, true)
            st.gravity = Gravity.CENTER
            st.setOnClickListener { Radio.toggleFav(this, s); render() }
            row.addView(st, LinearLayout.LayoutParams(dp(46), dp(46)))
            if (s.query.isEmpty()) {
                val x = label("\u2715", 16f, pal.sub, true)
                x.gravity = Gravity.CENTER
                x.setOnClickListener { val l = Radio.stations(this); l.removeAll { it.name == s.name && it.url == s.url }; Radio.save(this, l); render() }
                row.addView(x, LinearLayout.LayoutParams(dp(40), dp(40)))
            }
            row.setOnClickListener { Radio.play(this, s); render() }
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
            now.text = c?.let { (if (it.freq.isNotEmpty()) it.freq + "  " else "") + it.name } ?: "Pick a station"
            sub.text = when (Radio.state) { "loading" -> if (Radio.note.isEmpty()) "Connecting\u2026" else Radio.note; "playing" -> "Playing"; "error" -> Radio.note.ifEmpty { "Could not play this station" }; else -> "" }
            stopBtn.visibility = if (Radio.state == "stopped") View.GONE else View.VISIBLE
            ui.postDelayed(this, 700)
        }
    }

    override fun onResume() {
        super.onResume()
        ui.post(tick)
        if (!Prefs.get(this).getBoolean("radio_cape_done", false)) Thread { Radio.refreshCape(this); runOnUiThread { render() } }.start()
    }
}
