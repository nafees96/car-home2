package com.nafees.carhome.radio

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** The phone screen: a sleek station list; the chosen station's logo fills the background while it plays. */
class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var bg: ImageView
    private lateinit var art: ImageView
    private lateinit var title: TextView
    private lateinit var status: TextView
    private lateinit var playBtn: TextView
    private lateinit var favChip: TextView
    private var browser: MediaBrowserCompat? = null
    private var ctl: MediaControllerCompat? = null
    private var shown: List<St> = emptyList()
    private var onlyFav = false
    private var playing = false
    private var shownId = ""

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun round(color: Int, r: Int) = GradientDrawable().also { it.setColor(color); it.cornerRadius = dp(r).toFloat() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.parseColor("#0B1220")
        val frame = FrameLayout(this)
        frame.setBackgroundColor(Color.parseColor("#0B1220"))
        bg = ImageView(this); bg.scaleType = ImageView.ScaleType.CENTER_CROP; bg.alpha = 0f
        frame.addView(bg, FrameLayout.LayoutParams(-1, -1))
        val shade = View(this)
        shade.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x990B1220.toInt(), 0xE60B1220.toInt(), 0xFA0B1220.toInt()))
        frame.addView(shade, FrameLayout.LayoutParams(-1, -1))

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(18), dp(40), dp(18), dp(8))

        val top = LinearLayout(this)
        top.gravity = Gravity.CENTER_VERTICAL
        val brand = TextView(this); brand.text = "CAPE RADIO"; brand.textSize = 15f; brand.letterSpacing = 0.3f
        brand.setTextColor(Color.parseColor("#FFB347")); brand.typeface = android.graphics.Typeface.DEFAULT_BOLD
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        favChip = chip("\u2605 Favourites") { onlyFav = !onlyFav; fill() }
        top.addView(favChip)
        top.addView(chip("Update") { update() })
        top.addView(chip("+") { addOwn() })
        root.addView(top)

        art = ImageView(this)
        art.scaleType = ImageView.ScaleType.CENTER_CROP
        art.clipToOutline = true
        art.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat()) }
        }
        art.elevation = dp(10).toFloat()
        root.addView(art, LinearLayout.LayoutParams(dp(190), dp(190)).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = dp(18) })
        title = TextView(this); title.textSize = 26f; title.setTextColor(Color.WHITE); title.gravity = Gravity.CENTER
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD; title.text = "Pick a station"; title.maxLines = 2
        root.addView(title, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(14) })
        status = TextView(this); status.textSize = 14f; status.setTextColor(0xFFB8C2CF.toInt()); status.gravity = Gravity.CENTER
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        playBtn = TextView(this); playBtn.text = "\u25B6"; playBtn.textSize = 26f; playBtn.gravity = Gravity.CENTER
        playBtn.setTextColor(Color.parseColor("#0B1220")); playBtn.background = round(Color.parseColor("#FFB347"), 36)
        playBtn.setOnClickListener {
            val t = ctl?.transportControls ?: return@setOnClickListener
            if (playing) t.stop() else t.play()
        }
        root.addView(playBtn, LinearLayout.LayoutParams(dp(72), dp(72)).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = dp(10); it.bottomMargin = dp(8) })

        list = ListView(this)
        list.divider = null
        list.selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        list.setOnItemClickListener { _, _, i, _ -> ctl?.transportControls?.playFromMediaId(shown[i].id, null) }
        list.setOnItemLongClickListener { _, _, i, _ -> toggleFav(shown[i]); true }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        val tip = TextView(this)
        tip.text = "Tap the star for favourites. In Android Auto, open Cape Radio from the app list."
        tip.textSize = 11f; tip.setTextColor(0xFF7E8A99.toInt()); tip.gravity = Gravity.CENTER
        root.addView(tip)
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        setContentView(frame)
        fill()

        browser = MediaBrowserCompat(this, ComponentName(this, RadioService::class.java), object : MediaBrowserCompat.ConnectionCallback() {
            override fun onConnected() {
                val c = MediaControllerCompat(this@MainActivity, browser!!.sessionToken)
                ctl = c
                c.registerCallback(object : MediaControllerCompat.Callback() {
                    override fun onMetadataChanged(m: MediaMetadataCompat?) { show(c) }
                    override fun onPlaybackStateChanged(s: PlaybackStateCompat?) { show(c) }
                })
                show(c)
            }
        }, null)
        browser!!.connect()
        Thread { Stations.ensurePresets(this); runOnUiThread { fill() } }.start()
    }

    private fun chip(t: String, f: () -> Unit): TextView {
        val x = TextView(this); x.text = t; x.textSize = 13f; x.setTextColor(Color.WHITE)
        x.setPadding(dp(12), dp(7), dp(12), dp(7)); x.background = round(0x33FFFFFF, 18)
        x.setOnClickListener { f() }
        x.layoutParams = LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = dp(6) }
        return x
    }

    private fun toggleFav(s: St) {
        Stations.toggleFav(this, s.id)
        fill()
    }

    private fun show(c: MediaControllerCompat) {
        val st = c.playbackState?.state ?: PlaybackStateCompat.STATE_STOPPED
        val m = c.metadata
        val id = m?.getString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID) ?: ""
        playing = st == PlaybackStateCompat.STATE_PLAYING || st == PlaybackStateCompat.STATE_BUFFERING
        playBtn.text = if (playing) "\u25A0" else "\u25B6"
        val s = Stations.find(this, id)
        if (s == null || st == PlaybackStateCompat.STATE_STOPPED && id.isEmpty()) {
            status.text = ""
            return
        }
        title.text = (if (s.freq.isNotEmpty()) s.freq + "  " else "") + s.name
        status.text = when (st) {
            PlaybackStateCompat.STATE_PLAYING -> "\u25CF LIVE"
            PlaybackStateCompat.STATE_BUFFERING -> m?.getString(MediaMetadataCompat.METADATA_KEY_ARTIST)?.takeIf { it != "Live" } ?: "Connecting\u2026"
            PlaybackStateCompat.STATE_ERROR -> c.playbackState?.errorMessage?.toString() ?: "Could not play"
            else -> "Stopped"
        }
        if (id != shownId) { shownId = id; showLogo(s) }
    }

    /** Puts the station logo in the big tile and, softened and dimmed, across the whole background. */
    private fun showLogo(s: St) {
        val ph = Logos.placeholder(s)
        setArt(ph)
        Thread {
            val l = Logos.get(this, s)
            if (l != null) runOnUiThread { if (shownId == s.id) setArt(l) }
        }.start()
    }

    private fun setArt(b: Bitmap) {
        art.setImageBitmap(b)
        bg.setImageBitmap(Logos.soft(b))
        if (Build.VERSION.SDK_INT >= 31) bg.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(40f, 40f, android.graphics.Shader.TileMode.CLAMP))
        bg.animate().alpha(1f).setDuration(500).start()
    }

    private fun fill() {
        val all = Stations.load(this)
        val f = Stations.favourites(this)
        favChip.background = round(if (onlyFav) 0x88FFB347.toInt() else 0x33FFFFFF, 18)
        favChip.text = if (onlyFav) "All" else "\u2605 Favourites"
        shown = all.filter { !onlyFav || it.id in f }.sortedWith(compareByDescending<St> { it.id in f }.thenBy { p -> Stations.presets.indexOfFirst { it.id == p.id }.let { if (it < 0) 99 else it } })
        list.adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(i: Int) = shown[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, g: ViewGroup): View {
                val s = shown[i]
                val row = LinearLayout(this@MainActivity)
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(dp(10), dp(8), dp(6), dp(8))
                row.background = round(if (s.id == shownId) 0x44FFB347 else 0x22FFFFFF, 16)
                val img = ImageView(this@MainActivity)
                img.scaleType = ImageView.ScaleType.CENTER_CROP
                img.clipToOutline = true
                img.outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(10).toFloat()) }
                }
                val cached = Logos.cached(this@MainActivity, s)
                img.setImageBitmap(cached ?: Logos.placeholder(s, 96))
                if (cached == null && s.logo.startsWith("http")) Thread { val l = Logos.get(this@MainActivity, s); if (l != null) img.post { img.setImageBitmap(l) } }.start()
                row.addView(img, LinearLayout.LayoutParams(dp(46), dp(46)))
                val col = LinearLayout(this@MainActivity); col.orientation = LinearLayout.VERTICAL
                val n = TextView(this@MainActivity); n.text = s.name; n.textSize = 17f; n.setTextColor(Color.WHITE); n.maxLines = 1
                n.typeface = android.graphics.Typeface.DEFAULT_BOLD
                val sub = TextView(this@MainActivity); sub.text = if (s.freq.isNotEmpty()) s.freq + " FM" else "Live stream"; sub.textSize = 12f; sub.setTextColor(0xFF9AA6B4.toInt())
                col.addView(n); col.addView(sub)
                row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.leftMargin = dp(12) })
                val fav = s.id in f
                val star = TextView(this@MainActivity); star.text = if (fav) "\u2605" else "\u2606"; star.textSize = 24f
                star.setTextColor(if (fav) Color.parseColor("#FFB347") else 0xFF8893A0.toInt()); star.gravity = Gravity.CENTER
                star.setOnClickListener { toggleFav(s) }
                row.addView(star, LinearLayout.LayoutParams(dp(48), dp(48)))
                val outer = FrameLayout(this@MainActivity)
                outer.setPadding(0, dp(3), 0, dp(3))
                outer.addView(row)
                return outer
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
