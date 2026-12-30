package com.nafees.carhome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.os.SystemClock
import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket

/** Talks to the "Car Home Link" app on the S25 over the hotspot: notifications, music, battery, call buttons. */
object Link {
    class Note(val key: String, val app: String, val title: String, val text: String, val time: Long)

    @Volatile var connected = false
    @Volatile var battery = -1
    @Volatile var charging = false
    @Volatile var name = ""
    @Volatile var mediaTitle: String? = null
    @Volatile var mediaArtist: String? = null
    @Volatile var mediaPlaying = false
    @Volatile var mediaArt: Bitmap? = null
    @Volatile private var mediaPos = 0L
    @Volatile var mediaDur = 0L
    @Volatile private var mediaStamp = 0L
    @Volatile var ringing = false
    @Volatile var status = "Not connected"
    val notes = ArrayList<Note>()
    private var pending: Note? = null
    @Volatile private var out: PrintWriter? = null
    @Volatile private var running = false
    private var thread: Thread? = null

    fun position(): Long {
        if (!mediaPlaying) return mediaPos
        return (mediaPos + (SystemClock.elapsedRealtime() - mediaStamp)).coerceAtMost(if (mediaDur > 0) mediaDur else Long.MAX_VALUE)
    }

    @Synchronized fun popNote(): Note? { val n = pending; pending = null; return n }
    @Synchronized fun noteList(): List<Note> = ArrayList(notes)

    fun send(cmd: String, v: Long = 0L) {
        val o = out ?: return
        Thread {
            try { o.println(JSONObject().put("c", cmd).put("v", v).toString()) } catch (e: Exception) { /* link dropped */ }
        }.start()
    }

    private fun gateway(c: Context): String? {
        val manual = Prefs.get(c).getString("link_ip", "") ?: ""
        if (manual.isNotBlank()) return manual.trim()
        return try {
            val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val g = wm.dhcpInfo.gateway
            if (g == 0) null else "${g and 0xFF}.${(g shr 8) and 0xFF}.${(g shr 16) and 0xFF}.${(g shr 24) and 0xFF}"
        } catch (e: Exception) { null }
    }

    fun start(c: Context) {
        if (running) return
        running = true
        val app = c.applicationContext
        val t = Thread {
            while (running) {
                if (!Prefs.get(app).getBoolean("link_on", true)) { status = "Switched off"; sleep(4000); continue }
                val host = gateway(app)
                if (host == null) { status = "Wi-Fi not connected"; sleep(5000); continue }
                status = "Looking for the S25 at $host\u2026"
                try {
                    val s = Socket()
                    s.connect(InetSocketAddress(host, 8765), 3000)
                    s.soTimeout = 20000
                    val rd = BufferedReader(InputStreamReader(s.getInputStream(), "UTF-8"))
                    out = PrintWriter(s.getOutputStream(), true)
                    connected = true
                    status = "Connected to the S25"
                    while (running) {
                        val line = rd.readLine() ?: break
                        try { handle(JSONObject(line)) } catch (e: Exception) { /* bad line, skip */ }
                    }
                    s.close()
                } catch (e: Exception) {
                    status = "S25 link not found at $host (is Car Home Link open on the S25?)"
                }
                connected = false
                out = null
                ringing = false
                mediaTitle = null
                sleep(4000)
            }
        }
        t.isDaemon = true
        thread = t
        t.start()
    }

    private fun sleep(ms: Long) { try { Thread.sleep(ms) } catch (e: InterruptedException) { /* wake */ } }

    @Synchronized private fun handle(j: JSONObject) {
        when (j.optString("t")) {
            "hello", "bat" -> {
                battery = j.optInt("bat", battery)
                charging = j.optBoolean("chg", charging)
                if (j.has("name")) name = j.optString("name")
            }
            "media" -> {
                mediaTitle = j.optString("title").ifBlank { null }
                mediaArtist = j.optString("artist").ifBlank { null }
                mediaPlaying = j.optBoolean("playing")
                mediaPos = j.optLong("pos")
                mediaDur = j.optLong("dur")
                mediaStamp = SystemClock.elapsedRealtime()
                if (j.has("art")) {
                    val raw = j.optString("art")
                    mediaArt = if (raw.isEmpty()) null else try {
                        val b = Base64.decode(raw, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(b, 0, b.size)
                    } catch (e: Exception) { null }
                }
            }
            "nomedia" -> { mediaTitle = null; mediaArt = null }
            "notif" -> {
                val n = Note(j.optString("id"), j.optString("app"), j.optString("title"), j.optString("text"), j.optLong("time", System.currentTimeMillis()))
                notes.removeAll { it.key == n.key }
                notes.add(0, n)
                while (notes.size > 40) notes.removeAt(notes.size - 1)
                if (!j.optBoolean("quiet")) pending = n
            }
            "notif_rm" -> { val k = j.optString("id"); notes.removeAll { it.key == k } }
            "call" -> ringing = j.optString("state") == "ringing"
        }
    }
}

/** Everything from the S25: link status, calls and the notification list. */
class S25Activity : BaseActivity() {
    override val screenTitle = "Your S25"
    private lateinit var statusTv: TextView
    private lateinit var callRow: LinearLayout
    private lateinit var list: LinearLayout
    private var key = ""

    private fun btn(text: String, color: Int, onClick: () -> Unit): TextView {
        val b = label(text, 17f, 0xFFFFFFFF.toInt(), true)
        b.gravity = android.view.Gravity.CENTER
        b.background = roundBg(color, 14)
        b.setOnClickListener { onClick() }
        b.pressScale()
        return b
    }

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setPadding(dp(12), dp(2), dp(12), dp(8))
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        statusTv = label("", 17f, pal.text, true)
        statusTv.background = roundBg(pal.card, 16)
        statusTv.setPadding(dp(14), dp(12), dp(14), dp(12))
        left.addView(statusTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        callRow = LinearLayout(this)
        callRow.orientation = LinearLayout.HORIZONTAL
        callRow.visibility = View.GONE
        callRow.addView(btn("Answer", 0xFF2E9E5B.toInt()) { Link.send("answer") }, LinearLayout.LayoutParams(0, dp(56), 1f).also { it.setMargins(0, dp(8), dp(4), 0) })
        callRow.addView(btn("Decline", 0xFFD93A3A.toInt()) { Link.send("reject") }, LinearLayout.LayoutParams(0, dp(56), 1f).also { it.setMargins(dp(4), dp(8), 0, 0) })
        left.addView(callRow)
        val aa = btn("Android Auto & CarPlay", 0x00000000) { projection() }
        aa.setTextColor(pal.text)
        aa.background = pressable(pal.card, pal.accent, 14)
        left.addView(aa, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).also { it.topMargin = dp(8) })
        val help = label("Install \"Car Home Link\" on the S25, turn on its notification access, switch on the hotspot and connect the Mate to it.", 12f, pal.sub)
        help.setPadding(dp(4), dp(10), dp(4), 0)
        left.addView(help)
        root.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.8f).also { it.setMargins(dp(4), dp(4), dp(4), dp(4)) })
        val sv = android.widget.ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        sv.addView(list)
        root.addView(sv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.4f).also { it.setMargins(dp(4), dp(4), dp(4), dp(4)) })
        return root
    }

    private val tick = object : Runnable {
        override fun run() {
            statusTv.text = if (Link.connected)
                "\u25CF Connected to ${Link.name.ifBlank { "S25" }}\n" + (if (Link.battery >= 0) "Battery ${Link.battery}%" + (if (Link.charging) "  \u26A1" else "") else "")
            else "\u25CB " + Link.status
            callRow.visibility = if (Link.ringing) View.VISIBLE else View.GONE
            val notes = Link.noteList()
            val k = notes.joinToString("|") { it.key + it.time }
            if (k != key) {
                key = k
                list.removeAllViews()
                if (notes.isEmpty()) list.addView(label("No notifications yet.", 15f, pal.sub).also { it.setPadding(dp(8), dp(8), 0, 0) })
                for (n in notes) {
                    val t = label(n.app + "\n" + (if (n.title.isNotBlank()) n.title + "\n" else "") + n.text, 14f, pal.text)
                    t.setPadding(dp(14), dp(10), dp(14), dp(10))
                    t.background = roundBg(pal.card, 14)
                    list.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).also { it.setMargins(0, dp(3), 0, dp(3)) })
                }
            }
            ui.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        ui.post(tick)
    }
}
