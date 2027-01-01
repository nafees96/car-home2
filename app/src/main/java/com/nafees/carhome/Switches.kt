package com.nafees.carhome

import android.app.AlertDialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Your own light / geyser / TV switches. Each one sends a web link when tapped (Home Assistant, Shelly, Tasmota, IFTTT, Tuya bridges and so on). */
object Switches {
    class Sw(var name: String, var on: String, var off: String, var body: String, var token: String, var state: Boolean)

    fun load(c: Context): MutableList<Sw> {
        val out = ArrayList<Sw>()
        try {
            val a = JSONArray(Prefs.get(c).getString("switches", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Sw(o.optString("n"), o.optString("on"), o.optString("off"), o.optString("b"), o.optString("t"), o.optBoolean("s")))
            }
        } catch (e: Exception) { /* empty */ }
        return out
    }

    fun save(c: Context, l: List<Sw>) {
        val a = JSONArray()
        for (s in l) a.put(JSONObject().put("n", s.name).put("on", s.on).put("off", s.off).put("b", s.body).put("t", s.token).put("s", s.state))
        Prefs.get(c).edit().putString("switches", a.toString()).apply()
    }

    /** Sends the link for turning [s] on or off. A link that starts with "POST " is sent as POST, anything else as GET. */
    fun fire(c: Context, s: Sw, turnOn: Boolean, done: (Boolean) -> Unit) {
        var link = (if (turnOn) s.on else s.off).ifBlank { s.on }.trim()
        if (link.isEmpty()) { done(false); return }
        Thread {
            var ok = false
            try {
                val post = link.startsWith("POST ", true)
                if (post) link = link.substring(5).trim()
                val u = URL(link)
                val h = u.openConnection() as HttpURLConnection
                h.connectTimeout = 4000; h.readTimeout = 5000
                if (s.token.isNotBlank()) h.setRequestProperty("Authorization", "Bearer " + s.token.trim())
                if (post || s.body.isNotBlank()) {
                    h.requestMethod = "POST"
                    h.doOutput = true
                    h.setRequestProperty("Content-Type", "application/json")
                    h.outputStream.use { it.write((if (s.body.isBlank()) "{}" else s.body).toByteArray()) }
                }
                ok = h.responseCode in 200..299
                h.disconnect()
            } catch (e: Exception) { /* no answer */ }
            android.os.Handler(android.os.Looper.getMainLooper()).post { done(ok) }
        }.start()
    }

    fun view(a: BaseActivity, pal: Palette): View {
        val sv = HorizontalScrollView(a)
        sv.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(a)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        sv.addView(row)
        fun build() {
            row.removeAllViews()
            val list = load(a)
            for (s in list) {
                val t = a.label(s.name + "\n" + (if (s.state) "On" else "Off"), 15f, if (s.state) 0xFF1B1B1B.toInt() else pal.text, true)
                t.gravity = Gravity.CENTER
                t.setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8))
                t.background = a.roundBg(if (s.state) 0xFFFFD54F.toInt() else pal.card, 16)
                t.setOnClickListener {
                    val want = !s.state
                    fire(a, s, want) { ok ->
                        if (ok) { s.state = want; save(a, list); build() } else a.toast("${s.name}: no answer. Check the link in its settings")
                    }
                }
                t.setOnLongClickListener { edit(a, s, list) { build() }; true }
                row.addView(t, LinearLayout.LayoutParams(a.dp(118), LinearLayout.LayoutParams.MATCH_PARENT).also { it.setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4)) })
            }
            val add = a.label("+\nAdd switch", 14f, pal.sub, true)
            add.gravity = Gravity.CENTER
            add.background = a.roundBg(pal.card, 16)
            add.setOnClickListener { val n = Sw("", "", "", "", "", false); edit(a, n, list, true) { build() } }
            row.addView(add, LinearLayout.LayoutParams(a.dp(118), LinearLayout.LayoutParams.MATCH_PARENT).also { it.setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4)) })
        }
        build()
        return sv
    }

    private fun edit(a: BaseActivity, s: Sw, list: MutableList<Sw>, isNew: Boolean = false, changed: () -> Unit) {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(a.dp(20), a.dp(8), a.dp(20), 0)
        fun field(hint: String, v: String): EditText {
            val e = EditText(a); e.hint = hint; e.setText(v); e.setSingleLine(true); col.addView(e); return e
        }
        val n = field("Name, e.g. Lounge light", s.name)
        val on = field("Link to turn ON (or toggle), e.g. http://192.168.1.50/relay/0?turn=on", s.on)
        val off = field("Link to turn OFF (leave empty to reuse the ON link)", s.off)
        val body = field("Optional JSON body, e.g. {\"entity_id\":\"light.lounge\"}", s.body)
        val tok = field("Optional access token (Home Assistant)", s.token)
        val b = AlertDialog.Builder(a).setTitle(if (isNew) "New switch" else "Edit switch").setView(col)
            .setPositiveButton("Save") { _, _ ->
                s.name = n.text.toString().ifBlank { "Switch" }; s.on = on.text.toString(); s.off = off.text.toString()
                s.body = body.text.toString(); s.token = tok.text.toString()
                if (isNew) list.add(s)
                save(a, list); changed()
            }
            .setNegativeButton("Cancel", null)
        if (!isNew) b.setNeutralButton("Delete") { _, _ -> list.remove(s); save(a, list); changed() }
        b.show()
    }
}
