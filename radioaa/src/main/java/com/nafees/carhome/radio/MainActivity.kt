package com.nafees.carhome.radio

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.graphics.Color
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.session.MediaControllerCompat
import android.view.Gravity
import android.widget.*

/** The phone screen: pick and play stations, star favourites, update the Western Cape list. Android Auto shows the same stations. */
class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var status: TextView
    private var browser: MediaBrowserCompat? = null
    private var ctl: MediaControllerCompat? = null
    private var shown: List<St> = emptyList()
    private var onlyFav = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(16), dp(28), dp(16), dp(10))
        val title = TextView(this); title.text = "Cape Radio"; title.textSize = 28f; title.setTextColor(Color.WHITE)
        status = TextView(this); status.textSize = 14f; status.setTextColor(0xFFAAB4C0.toInt())
        root.addView(title); root.addView(status)
        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        fun btn(t: String, f: () -> Unit): Button { val x = Button(this); x.text = t; x.setOnClickListener { f() }; return x }
        val tab = btn("Favourites") { }
        tab.setOnClickListener { onlyFav = !onlyFav; tab.text = if (onlyFav) "Show all" else "Favourites"; fill() }
        bar.addView(tab)
        bar.addView(btn("Update") { update() })
        bar.addView(btn("Stop") { ctl?.transportControls?.stop() })
        bar.addView(btn("+") { addOwn() })
        root.addView(bar)
        list = ListView(this)
        list.setOnItemClickListener { _, _, i, _ -> ctl?.transportControls?.playFromMediaId(shown[i].id, null) }
        list.setOnItemLongClickListener { _, _, i, _ ->
            val on = Stations.toggleFav(this, shown[i].id)
            Toast.makeText(this, if (on) "Added to favourites" else "Removed from favourites", Toast.LENGTH_SHORT).show()
            fill(); true
        }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        val tip = TextView(this)
        tip.text = "Press and hold a station for favourites. In Android Auto, open the app list and choose Cape Radio."
        tip.textSize = 12f; tip.setTextColor(0xFF8893A0.toInt())
        root.addView(tip)
        setContentView(root)
        fill()
        browser = MediaBrowserCompat(this, ComponentName(this, RadioService::class.java), object : MediaBrowserCompat.ConnectionCallback() {
            override fun onConnected() {
                val c = MediaControllerCompat(this@MainActivity, browser!!.sessionToken)
                ctl = c
                c.registerCallback(object : MediaControllerCompat.Callback() {
                    override fun onMetadataChanged(m: android.support.v4.media.MediaMetadataCompat?) { show(c) }
                    override fun onPlaybackStateChanged(s: android.support.v4.media.session.PlaybackStateCompat?) { show(c) }
                })
                show(c)
            }
        }, null)
        browser!!.connect()
        Thread { Stations.ensurePresets(this); runOnUiThread { fill() } }.start()
    }

    private fun show(c: MediaControllerCompat) {
        val t = c.metadata?.getString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE) ?: ""
        val a = c.metadata?.getString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ARTIST) ?: ""
        status.text = if (c.playbackState?.state == android.support.v4.media.session.PlaybackStateCompat.STATE_STOPPED) "Stopped" else "$t   $a"
    }

    private fun fill() {
        val all = Stations.load(this)
        val f = Stations.favourites(this)
        shown = (if (onlyFav) all.filter { it.id in f } else all).sortedByDescending { it.id in f }.let { s ->
            // presets stay on top among equal favourites
            s.sortedWith(compareByDescending<St> { it.id in f }.thenBy { p -> Stations.presets.indexOfFirst { it.id == p.id }.let { if (it < 0) 99 else it } })
        }
        list.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, shown.map { (if (it.id in f) "\u2605  " else "     ") + (if (it.freq.isNotEmpty()) it.freq + "   " else "") + it.name }) {
            override fun getView(p: Int, v: android.view.View?, g: android.view.ViewGroup): android.view.View {
                val t = super.getView(p, v, g) as TextView
                t.setTextColor(Color.WHITE); t.textSize = 18f; t.setPadding(dp(8), dp(14), dp(8), dp(14))
                return t
            }
        }
    }

    private fun update() {
        status.text = "Finding Western Cape stations\u2026"
        Thread {
            val n = Stations.refresh(this)
            runOnUiThread { status.text = "$n stations saved"; fill() }
        }.start()
    }

    private fun addOwn() {
        val box = LinearLayout(this); box.orientation = LinearLayout.VERTICAL; box.setPadding(dp(20), dp(8), dp(20), 0)
        val n = EditText(this); n.hint = "Station name"
        val u = EditText(this); u.hint = "Stream link (http...)"
        box.addView(n); box.addView(u)
        AlertDialog.Builder(this).setTitle("Add a station").setView(box).setPositiveButton("Add") { _, _ ->
            val nm = n.text.toString().trim(); val ur = u.text.toString().trim()
            if (nm.isNotEmpty() && ur.startsWith("http")) { Stations.addOwn(this, nm, ur); fill() }
            else Toast.makeText(this, "Need a name and a link starting with http", Toast.LENGTH_SHORT).show()
        }.setNegativeButton("Cancel", null).show()
    }

    override fun onDestroy() { browser?.disconnect(); super.onDestroy() }
}
