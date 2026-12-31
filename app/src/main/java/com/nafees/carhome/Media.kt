package com.nafees.carhome

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

/** Does nothing by itself. Once the user switches on "notification access" for Car Home, Android lets us read the song title. */
class NowPlayingService : NotificationListenerService() {
    override fun onListenerConnected() {
        try { activeNotifications?.forEach { NavNotif.take(this, it) } } catch (e: Exception) { }
    }
    override fun onNotificationPosted(sbn: android.service.notification.StatusBarNotification) { NavNotif.take(this, sbn) }
    override fun onNotificationRemoved(sbn: android.service.notification.StatusBarNotification) { NavNotif.drop(sbn) }
}

/** Full-screen player: big cover on the left, controls on the right, blurred cover as the background. */
class MediaActivity : BaseActivity() {
    override val showBack = false
    override val showBar = false
    override val forceArt = true

    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var source: TextView
    private lateinit var hint: TextView
    private lateinit var artView: ImageView
    private lateinit var note: TextView
    private lateinit var seek: SeekBar
    private lateinit var posTv: TextView
    private lateinit var durTv: TextView
    private lateinit var playIcon: IconView
    private lateinit var muteIcon: IconView
    private lateinit var vol: SeekBar
    private var dragging = false
    private var showLyrics = false
    private lateinit var lyr: LinearLayout
    private lateinit var lyrLines: List<TextView>
    private lateinit var mid: LinearLayout
    private var volDragging = false
    private var trackLen = 0L
    private var lastArt: Bitmap? = null

    private fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

    private fun circle(kind: String, sizeDp: Int, filled: Boolean, onClick: () -> Unit): Pair<View, IconView> {
        val f = FrameLayout(this)
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(if (filled) pal.accent else (if (pal.dark) 0x30FFFFFF else 0x22000000))
        if (!filled) d.setStroke(dp(1), if (pal.dark) 0x30FFFFFF else 0x20000000)
        f.background = d
        val ic = IconView(this, kind, if (filled) (if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt()) else pal.text)
        f.addView(ic, FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp), Gravity.CENTER))
        f.isClickable = true
        f.setOnClickListener { onClick() }
        f.pressScale()
        return Pair(f, ic)
    }

    private fun chip(text: String, onClick: () -> Unit): TextView {
        val t = label(text, 14f, pal.text, true)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(14), dp(7), dp(14), dp(7))
        t.background = roundBg(if (pal.dark) 0x30FFFFFF else 0x22000000, 18)
        t.setOnClickListener { onClick() }
        t.pressScale()
        return t
    }

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setPadding(dp(22), dp(16), dp(22), dp(16))

        // cover
        val artBox = FrameLayout(this)
        artBox.background = roundBg(if (pal.dark) 0x30FFFFFF else 0x22000000, 22)
        artBox.clipToOutline = true
        artBox.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(22).toFloat()) }
        }
        artView = ImageView(this)
        artView.scaleType = ImageView.ScaleType.CENTER_CROP
        artBox.addView(artView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        note = label("\u266A", 90f, pal.sub)
        note.gravity = Gravity.CENTER
        artBox.addView(note, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        artBox.elevation = dp(10).toFloat()
        val alp = LinearLayout.LayoutParams(dp(300), LinearLayout.LayoutParams.MATCH_PARENT)
        root.addView(artBox, alp)
        artBox.addOnLayoutChangeListener { v, _, t, _, b, _, _, _, _ ->
            val h = b - t
            if (h > 0 && v.layoutParams.width != h) { v.layoutParams.width = h; v.post { v.requestLayout() } }
        }

        // right column
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(26), 0, 0, 0)

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(circle("back", 40, false) { finish() }.first, LinearLayout.LayoutParams(dp(42), dp(42)))
        source = label("", 13f, pal.sub, true)
        source.setPadding(dp(12), 0, 0, 0)
        top.addView(source, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(makeBattery(15f))
        col.addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)))

        mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        mid.gravity = Gravity.CENTER_VERTICAL
        title = label("Nothing playing", 30f, pal.text, true)
        title.maxLines = 2
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        artist = label("", 18f, pal.sub)
        artist.maxLines = 1
        hint = label("", 12f, pal.sub)
        hint.maxLines = 2
        mid.addView(title)
        mid.addView(artist)
        mid.addView(hint)
        lyr = LinearLayout(this)
        lyr.orientation = LinearLayout.VERTICAL
        lyr.gravity = Gravity.CENTER_VERTICAL
        val sizes = floatArrayOf(14f, 16f, 26f, 16f, 14f)
        val tl = ArrayList<TextView>()
        for (k in sizes.indices) {
            val t = label("", sizes[k], if (k == 2) pal.accent else pal.sub, k == 2)
            t.maxLines = 2
            t.ellipsize = android.text.TextUtils.TruncateAt.END
            tl.add(t)
            lyr.addView(t)
        }
        lyrLines = tl
        lyr.visibility = View.GONE
        mid.addView(lyr)
        col.addView(mid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        // progress
        val seekRow = LinearLayout(this)
        seekRow.orientation = LinearLayout.HORIZONTAL
        seekRow.gravity = Gravity.CENTER_VERTICAL
        posTv = label("0:00", 13f, pal.sub)
        durTv = label("0:00", 13f, pal.sub)
        seek = SeekBar(this)
        seek.max = 1000
        seek.progressTintList = android.content.res.ColorStateList.valueOf(pal.accent)
        seek.thumbTintList = android.content.res.ColorStateList.valueOf(pal.accent)
        seek.setPadding(dp(14), dp(8), dp(14), dp(8))
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser && trackLen > 0) posTv.text = fmt(trackLen * p / 1000L) }
            override fun onStartTrackingTouch(sb: SeekBar?) { dragging = true }
            override fun onStopTrackingTouch(sb: SeekBar?) {
                dragging = false
                if (trackLen > 0 && sb != null) NowPlaying.seekTo(this@MediaActivity, trackLen * sb.progress / 1000L)
            }
        })
        seekRow.addView(posTv)
        seekRow.addView(seek, LinearLayout.LayoutParams(0, dp(38), 1f))
        seekRow.addView(durTv)
        col.addView(seekRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)))

        // transport
        val tr = LinearLayout(this)
        tr.orientation = LinearLayout.HORIZONTAL
        tr.gravity = Gravity.CENTER
        val prev = circle("prev", 52, false) { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        val play = circle("play", 70, true) { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        playIcon = play.second
        val next = circle("next", 52, false) { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        tr.addView(prev.first, LinearLayout.LayoutParams(dp(56), dp(56)).also { it.setMargins(dp(14), 0, dp(14), 0) })
        tr.addView(play.first, LinearLayout.LayoutParams(dp(74), dp(74)).also { it.setMargins(dp(14), 0, dp(14), 0) })
        tr.addView(next.first, LinearLayout.LayoutParams(dp(56), dp(56)).also { it.setMargins(dp(14), 0, dp(14), 0) })
        col.addView(tr, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(78)))

        // volume and extras
        val bot = LinearLayout(this)
        bot.orientation = LinearLayout.HORIZONTAL
        bot.gravity = Gravity.CENTER_VERTICAL
        val mute = circle("vol", 36, false) { toggleMute() }
        muteIcon = mute.second
        bot.addView(mute.first, LinearLayout.LayoutParams(dp(38), dp(38)))
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        vol = SeekBar(this)
        vol.max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        vol.progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        vol.progressTintList = android.content.res.ColorStateList.valueOf(pal.accent)
        vol.thumbTintList = android.content.res.ColorStateList.valueOf(pal.accent)
        vol.setPadding(dp(14), dp(8), dp(14), dp(8))
        vol.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) { volDragging = true }
            override fun onStopTrackingTouch(sb: SeekBar?) { volDragging = false }
        })
        bot.addView(vol, LinearLayout.LayoutParams(0, dp(38), 1f))
        val lyChip = chip("Lyrics") {
            showLyrics = !showLyrics
            title.visibility = if (showLyrics) View.GONE else View.VISIBLE
            artist.visibility = if (showLyrics) View.GONE else View.VISIBLE
            hint.visibility = if (showLyrics) View.GONE else View.VISIBLE
            lyr.visibility = if (showLyrics) View.VISIBLE else View.GONE
        }
        bot.addView(lyChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(8) })
        bot.addView(chip("Open player") { openMusicApp() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(8) })
        bot.addView(chip("Output") { safeStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Open Bluetooth settings yourself") },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(8) })
        col.addView(bot, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)))

        root.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        return root
    }

    private fun updateLyrics(c: Context) {
        val t = NowPlaying.title(c) ?: return
        Lyrics.request(t, NowPlaying.artist(c) ?: "", NowPlaying.duration(c))
        val ls = lyrLines
        for (x in ls) x.text = ""
        when (Lyrics.state) {
            0 -> ls[2].text = "Looking for lyrics\u2026"
            2 -> ls[2].text = "No lyrics found for this song"
            else -> {
                val l = Lyrics.lines
                if (l.isNotEmpty()) {
                    val cur = Lyrics.current(NowPlaying.position(c))
                    for (k in 0 until 5) {
                        val i = cur - 2 + k
                        ls[k].text = if (i in l.indices) l[i].s else ""
                    }
                    if (cur < 0) ls[2].text = "\u266A"
                } else {
                    ls[2].text = "Lyrics found but not timed. Showing the first lines:"
                    val p = (Lyrics.plain ?: "").lines().filter { it.isNotBlank() }
                    ls[3].text = p.getOrElse(0) { "" }
                    ls[4].text = p.getOrElse(1) { "" }
                }
            }
        }
    }

    private fun toggleMute() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 23) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
        } else {
            @Suppress("DEPRECATION")
            am.setStreamMute(AudioManager.STREAM_MUSIC, am.getStreamVolume(AudioManager.STREAM_MUSIC) != 0)
        }
    }

    private fun openMusicApp() {
        try {
            val i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Exception) {
            toast("No music app found. Open one from Apps.")
        }
    }

    private fun notificationAccessOn(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(packageName)
    }

    private val tick = object : Runnable {
        override fun run() {
            val c = this@MediaActivity
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (NowPlaying.active(c)) {
                title.text = NowPlaying.title(c) ?: "Playing"
                artist.text = NowPlaying.artist(c) ?: ""
                source.text = if (showLyrics) ((NowPlaying.title(c) ?: "") + "  \u2022  " + (NowPlaying.artist(c) ?: "")) else if (NowPlaying.remote(c)) "PLAYING FROM YOUR PHONE" else "NOW PLAYING"
                if (showLyrics) updateLyrics(c)
                hint.text = ""
                playIcon.set(if (NowPlaying.playing(c)) "pause" else "play")
                trackLen = NowPlaying.duration(c)
                if (trackLen > 0 && !dragging) {
                    val pos = NowPlaying.position(c).coerceIn(0L, trackLen)
                    seek.progress = (pos * 1000L / trackLen).toInt()
                    posTv.text = fmt(pos)
                    durTv.text = fmt(trackLen)
                }
                seek.isEnabled = trackLen > 0
                val b = NowPlaying.art(c)
                if (b !== lastArt) {
                    lastArt = b
                    if (b != null) { artView.setImageBitmap(b); note.visibility = View.GONE } else { artView.setImageDrawable(null); note.visibility = View.VISIBLE }
                }
            } else {
                title.text = "Nothing playing"
                artist.text = ""
                source.text = ""
                playIcon.set("play")
                hint.text = if (notificationAccessOn()) "Start a song in your music app, or from your phone" else "Allow notification access for Car Home (Settings) so song titles and cover art show here"
                if (lastArt != null) { lastArt = null; artView.setImageDrawable(null) }
                note.visibility = View.VISIBLE
                seek.progress = 0; posTv.text = "0:00"; durTv.text = "0:00"; trackLen = 0L
            }
            if (!volDragging) vol.progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val muted = if (Build.VERSION.SDK_INT >= 23) am.isStreamMute(AudioManager.STREAM_MUSIC) else am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
            muteIcon.set(if (muted) "mute" else "vol")
            ui.postDelayed(this, 500)
        }
    }

    override fun onResume() {
        super.onResume()
        ui.post(tick)
    }
}
