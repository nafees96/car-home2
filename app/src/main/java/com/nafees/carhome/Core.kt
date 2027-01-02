package com.nafees.carhome

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.speech.RecognizerIntent
import android.text.TextUtils
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import kotlin.math.max

object Prefs {
    fun get(c: Context): SharedPreferences = c.getSharedPreferences("carhome", Context.MODE_PRIVATE)
}

class Palette(val bg: Int, val card: Int, val text: Int, val sub: Int, val accent: Int, val dark: Boolean)

object Theme {
    private fun accentFor(name: String, dark: Boolean): Int = when (name) {
        "red" -> if (dark) 0xFFFF6B6B.toInt() else 0xFFD32F2F.toInt()
        "green" -> if (dark) 0xFF66E08A.toInt() else 0xFF2E7D32.toInt()
        "purple" -> if (dark) 0xFFB388FF.toInt() else 0xFF6A3FD0.toInt()
        "orange" -> if (dark) 0xFFFFB066.toInt() else 0xFFE65100.toInt()
        "white" -> if (dark) 0xFFFFFFFF.toInt() else 0xFF16202B.toInt()
        else -> if (dark) 0xFF4FC3F7.toInt() else 0xFF0B79D0.toInt()
    }

    /** mode: auto (night after 18:00 and before 06:00), day, night, amoled */
    fun palette(ctx: Context): Palette {
        val b = basePalette(ctx)
        val custom = Prefs.get(ctx).getInt("accent_custom", 0)
        return if (custom != 0) Palette(b.bg, b.card, b.text, b.sub, custom, b.dark) else b
    }

    private fun basePalette(ctx: Context): Palette {
        val p = Prefs.get(ctx)
        val mode = p.getString("theme", "auto") ?: "auto"
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val night = when (mode) {
            "day" -> false
            "night", "amoled" -> true
            else -> hour < 6 || hour >= 18
        }
        val glassPref = p.getString("glass", "auto") ?: "auto"
        val glass = if (glassPref == "solid") false else if (glassPref == "glass") true else (p.getString("wall", "off") ?: "off") != "off"   // translucent cards when a wallpaper is showing
        val presetId = p.getString("preset", "none") ?: "none"
        if (presetId != "none") {
            val tp = Themes.byId(ctx, presetId)
            if (tp != null) {
                val card = if (glass) (tp.card and 0x00FFFFFF) or (0xC0 shl 24) else tp.card
                return Palette(tp.bg, card, tp.text, tp.sub, tp.accent, tp.dark)
            }
        }
        val accent = accentFor(p.getString("accent", "blue") ?: "blue", night)
        return when {
            mode == "amoled" -> Palette(0xFF000000.toInt(), (if (glass) 0xB0121212 else 0xFF121212).toInt(), 0xFFFFFFFF.toInt(), 0xFF9AA0A6.toInt(), accent, true)
            night -> Palette(0xFF10151C.toInt(), (if (glass) 0xB01C2430 else 0xFF1C2430).toInt(), 0xFFEAEFF5.toInt(), 0xFF8FA0B3.toInt(), accent, true)
            else -> Palette(0xFFF1F4F8.toInt(), (if (glass) 0xC8FFFFFF else 0xFFFFFFFF).toInt(), 0xFF16202B.toInt(), 0xFF5B6B7C.toInt(), accent, false)
        }
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.roundBg(color: Int, radiusDp: Int): GradientDrawable {
    val d = GradientDrawable()
    val a = (color ushr 24) and 0xFF
    val r = (color shr 16) and 0xFF
    val g = (color shr 8) and 0xFF
    val b = color and 0xFF
    val dark = (r * 3 + g * 6 + b) / 10 < 128
    // a soft light-from-above gradient and a hairline edge give cards a glassy, premium look
    fun mix(v: Int, t: Int, f: Float): Int = (v + (t - v) * f).toInt().coerceIn(0, 255)
    val t = if (dark) 255 else 255
    val top = (a shl 24) or (mix(r, t, if (dark) 0.10f else 0.0f) shl 16) or (mix(g, t, if (dark) 0.10f else 0.0f) shl 8) or mix(b, t, if (dark) 0.10f else 0.0f)
    val bot = (a shl 24) or (mix(r, 0, if (dark) 0.10f else 0.04f) shl 16) or (mix(g, 0, if (dark) 0.10f else 0.04f) shl 8) or mix(b, 0, if (dark) 0.10f else 0.04f)
    d.orientation = GradientDrawable.Orientation.TOP_BOTTOM
    d.colors = intArrayOf(top, bot)
    val scale = when (Prefs.get(this).getString("radius", "normal")) { "sharp" -> 0.3f; "round" -> 1.7f; else -> 1f }
    d.cornerRadius = dp(radiusDp).toFloat() * scale
    if (a > 0x30) d.setStroke(dp(1), if (dark) 0x26FFFFFF else 0x18000000)
    return d
}

/** Rounded background that changes colour while pressed, so a tap gives instant feedback. */
fun Context.pressable(normal: Int, pressed: Int, radiusDp: Int): StateListDrawable {
    val s = StateListDrawable()
    s.addState(intArrayOf(android.R.attr.state_pressed), roundBg(pressed, radiusDp))
    s.addState(intArrayOf(), roundBg(normal, radiusDp))
    return s
}

fun Context.label(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sizeSp
    t.setTextColor(color)
    if (bold) t.typeface = Typeface.DEFAULT_BOLD
    return t
}

fun Context.tile(pal: Palette, icon: String, title: String, sub: String = "", onClick: () -> Unit): View {
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    box.gravity = Gravity.CENTER
    box.background = pressable(pal.card, pal.accent, 16)
    box.setPadding(dp(6), dp(6), dp(6), dp(6))
    box.isClickable = true
    box.setOnClickListener { onClick() }
    box.pressScale()
    val ic = label(icon, 32f, pal.text)
    ic.gravity = Gravity.CENTER
    box.addView(ic)
    val tt = label(title, 17f, pal.text, true)
    tt.gravity = Gravity.CENTER
    box.addView(tt)
    if (sub.isNotEmpty()) {
        val ss = label(sub, 12f, pal.sub)
        ss.gravity = Gravity.CENTER
        box.addView(ss)
    }
    return box
}

/** Little squash animation when a card is pressed. */
fun View.pressScale() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }
        false
    }
}

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun Context.launchPackage(pkg: String): Boolean {
    val i = packageManager.getLaunchIntentForPackage(pkg) ?: return false
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try { startActivity(i); Running.note(pkg); true } catch (e: Exception) { false }
}

fun Context.isInstalled(pkg: String): Boolean = packageManager.getLaunchIntentForPackage(pkg) != null

fun Context.safeStart(i: Intent, failMsg: String = "Nothing on this phone can open that") {
    try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    } catch (e: ActivityNotFoundException) {
        toast(failMsg)
    } catch (e: Exception) {
        toast(failMsg)
    }
}

fun Context.mediaKey(code: Int) {
    when (NowPlaying.source(this)) {
        NowPlaying.Src.REMOTE -> {
            when (code) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> Link.send("next")
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> Link.send("prev")
                KeyEvent.KEYCODE_MEDIA_PAUSE -> Link.send("pause")
                KeyEvent.KEYCODE_MEDIA_PLAY -> Link.send("play")
                else -> Link.send(if (Link.mediaPlaying) "pause" else "play")
            }
            return
        }
        NowPlaying.Src.RADIO -> {
            when (code) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> Radio.step(this, 1)
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> Radio.step(this, -1)
                else -> Radio.stop()
            }
            return
        }
        NowPlaying.Src.LOCAL -> {
            val t = NowPlaying.controller(this)?.transportControls
            if (t != null) {
                val on = NowPlaying.playing(this)
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_NEXT -> t.skipToNext()
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> t.skipToPrevious()
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> t.pause()
                    KeyEvent.KEYCODE_MEDIA_PLAY -> t.play()
                    else -> if (on) t.pause() else t.play()
                }
                return
            }
        }
        NowPlaying.Src.NONE -> {
            // nothing playing: pressing play starts the last radio station
            if (code == KeyEvent.KEYCODE_MEDIA_PLAY || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                val r = Radio.current
                if (r != null) { Radio.play(this, r); return }
            }
        }
    }
    val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

object Pins {
    private val defaults = listOf("gb.xxy.hr", "com.waze", "com.google.android.apps.maps")

    fun list(c: Context): List<String> {
        val raw = Prefs.get(c).getString("pins", null) ?: return defaults.filter { c.isInstalled(it) }
        return raw.split(",").filter { it.isNotEmpty() }
    }

    fun toggle(c: Context, pkg: String): Boolean {
        val cur = list(c).toMutableList()
        val nowPinned = if (cur.contains(pkg)) { cur.remove(pkg); false } else { cur.add(pkg); true }
        Prefs.get(c).edit().putString("pins", cur.joinToString(",")).apply()
        return nowPinned
    }
}


/** Everything about the song that is playing, read from Android's media sessions (needs notification access once). */
object NowPlaying {
    private fun sessions(c: Context): List<MediaController> = try {
        val msm = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        msm.getActiveSessions(ComponentName(c, NowPlayingService::class.java))
    } catch (e: Exception) {
        emptyList()
    }

    private fun isOn(s: Int?) = s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING

    /** The player that is actually playing, otherwise a paused one. */
    fun controller(c: Context): MediaController? {
        val l = sessions(c)
        return l.firstOrNull { isOn(it.playbackState?.state) } ?: l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED } ?: l.firstOrNull()
    }

    private fun localActive(c: Context): Boolean {
        val s = controller(c)?.playbackState?.state ?: return false
        return isOn(s) || s == PlaybackState.STATE_PAUSED
    }

    enum class Src { LOCAL, RADIO, REMOTE, NONE }

    /** Decides whose music to show: what is really playing wins (this phone's players, then the radio, then the other phone); paused things come after. */
    fun source(c: Context): Src {
        val lc = controller(c)
        if (isOn(lc?.playbackState?.state)) return Src.LOCAL
        if (Radio.state == "playing" || Radio.state == "loading") return Src.RADIO
        if (Link.connected && Link.mediaTitle != null && Link.mediaPlaying) return Src.REMOTE
        if (localActive(c)) return Src.LOCAL
        if (Link.connected && Link.mediaTitle != null) return Src.REMOTE
        return Src.NONE
    }

    /** True when the music is on the other phone (through Car Home Link). */
    fun remote(c: Context): Boolean = source(c) == Src.REMOTE

    fun active(c: Context): Boolean = source(c) != Src.NONE

    private fun radioTitle(): String = Radio.current?.let { (if (it.freq.isNotEmpty()) it.freq + "  " else "") + it.name } ?: "Radio"

    fun title(c: Context): String? = when (source(c)) {
        Src.REMOTE -> Link.mediaTitle
        Src.RADIO -> radioTitle()
        Src.LOCAL -> controller(c)?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        Src.NONE -> null
    }
    fun artist(c: Context): String? = when (source(c)) {
        Src.REMOTE -> Link.mediaArtist
        Src.RADIO -> if (Radio.state == "loading") "Connecting\u2026" else "Live radio"
        Src.LOCAL -> controller(c)?.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        Src.NONE -> null
    }
    fun playing(c: Context): Boolean = when (source(c)) {
        Src.REMOTE -> Link.mediaPlaying
        Src.RADIO -> true
        Src.LOCAL -> isOn(controller(c)?.playbackState?.state)
        Src.NONE -> false
    }

    fun duration(c: Context): Long = when (source(c)) {
        Src.REMOTE -> Link.mediaDur
        Src.LOCAL -> controller(c)?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        else -> 0L
    }

    fun position(c: Context): Long {
        when (source(c)) {
            Src.REMOTE -> return Link.position()
            Src.LOCAL -> {}
            else -> return 0L
        }
        val st = controller(c)?.playbackState ?: return 0L
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING) pos += ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        return pos.coerceAtLeast(0L)
    }

    fun seekTo(c: Context, ms: Long) {
        when (source(c)) {
            Src.REMOTE -> Link.send("seek", ms)
            Src.LOCAL -> controller(c)?.transportControls?.seekTo(ms)
            else -> {}
        }
    }

    private var uriKey: String? = null
    private var uriBmp: Bitmap? = null

    fun art(c: Context): Bitmap? {
        val src = source(c)
        if (src == Src.REMOTE) return Link.mediaArt
        if (src != Src.LOCAL) return null
        val md = controller(c)?.metadata ?: return null
        val direct = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (direct != null) return direct
        // many players only give a link to the picture
        val u = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            ?: return null
        if (u == uriKey) return uriBmp
        uriKey = u
        uriBmp = null
        try {
            val uri = Uri.parse(u)
            if (uri.scheme == "content" || uri.scheme == "file" || uri.scheme == "android.resource") {
                c.contentResolver.openInputStream(uri)?.use { uriBmp = BitmapFactory.decodeStream(it) }
            }
        } catch (e: Exception) { uriBmp = null }
        return uriBmp
    }
}

/** Wallpaper helpers: the chosen photo, and a cheap blur for album-art backgrounds. */
object Wall {
    private var photoBmp: Bitmap? = null
    private var photoLoaded = false

    fun invalidate() { photoBmp = null; photoLoaded = false }

    fun photo(c: Context): Bitmap? {
        if (!photoLoaded) {
            photoLoaded = true
            try {
                val f = File(c.filesDir, "wall.jpg")
                if (f.exists()) photoBmp = BitmapFactory.decodeFile(f.absolutePath)
            } catch (e: Exception) { photoBmp = null }
        }
        return photoBmp
    }

    /** Saves a picture chosen by the user, scaled down so it is cheap to draw. */
    fun savePhoto(c: Context, uri: Uri): Boolean {
        return try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1600) sample *= 2
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return false
            FileOutputStream(File(c.filesDir, "wall.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            invalidate()
            true
        } catch (e: Exception) { false }
    }

    /** Soft, wide, dark-ish background made from the cover: shrink, box-blur a few times, stretch back up smoothly. */
    fun blur(src: Bitmap): Bitmap {
        val w = 96
        val h = 54
        val small = Bitmap.createScaledBitmap(src, w, h, true)
        var px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        repeat(3) { px = boxBlur(px, w, h, 4) }
        // lift the colour a little and darken so text stays readable
        for (i in px.indices) {
            val p = px[i]
            var r = ((p shr 16) and 0xFF) * 8 / 10
            var g = ((p shr 8) and 0xFF) * 8 / 10
            var b = (p and 0xFF) * 8 / 10
            val avg = (r + g + b) / 3
            r = (avg + (r - avg) * 14 / 10).coerceIn(0, 255)
            g = (avg + (g - avg) * 14 / 10).coerceIn(0, 255)
            b = (avg + (b - avg) * 14 / 10).coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return Bitmap.createScaledBitmap(out, 960, 540, true)
    }

    private fun boxBlur(src: IntArray, w: Int, h: Int, r: Int): IntArray {
        val tmp = IntArray(w * h)
        val dst = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0; var n = 0
            for (k in -r..r) {
                val xx = (x + k).coerceIn(0, w - 1)
                val p = src[y * w + xx]
                sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF; n++
            }
            tmp[y * w + x] = (0xFF shl 24) or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
        }
        for (y in 0 until h) for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0; var n = 0
            for (k in -r..r) {
                val yy = (y + k).coerceIn(0, h - 1)
                val p = tmp[yy * w + x]
                sr += (p shr 16) and 0xFF; sg += (p shr 8) and 0xFF; sb += p and 0xFF; n++
            }
            dst[y * w + x] = (0xFF shl 24) or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
        }
        return dst
    }
}

/** The always-visible bar at the bottom of every screen: home, menu, music controls, clock, weather, OBD status, voice. */
class BottomBar(private val a: BaseActivity, private val pal: Palette) {
    val view = LinearLayout(a)
    private val art = ImageView(a)
    private val title = a.label("", 14f, pal.text, true)
    private val artist = a.label("", 11f, pal.sub)
    private val playBtn = IconView(a, "play", pal.text)
    private val temp = a.label("", 14f, pal.text)
    private val obd = a.label("OBD", 12f, pal.sub, true)
    private var lastArt: Bitmap? = null
    private val appsRow = LinearLayout(a)
    private val closeAll = a.label("\u2715", 18f, pal.text, true)
    private var appsKey = ""
    private val prevBtn: IconView
    private val nextBtn: IconView

    private fun ibtn(kind: String, click: () -> Unit): IconView {
        val b = IconView(a, kind, pal.text)
        b.background = a.pressable(0x00000000, pal.accent, 12)
        b.setOnClickListener { click() }
        b.pressScale()
        return b
    }

    private fun btn(text: String, size: Float = 22f, click: () -> Unit): TextView {
        val b = a.label(text, size, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = a.pressable(0x00000000, pal.accent, 12)
        b.setOnClickListener { click() }
        return b
    }

    init {
        view.orientation = LinearLayout.HORIZONTAL
        view.gravity = Gravity.CENTER_VERTICAL
        view.background = a.roundBg(if (pal.dark) 0xE6141A22.toInt() else 0xE6FFFFFF.toInt(), 0)
        view.setPadding(a.dp(6), a.dp(3), a.dp(6), a.dp(3))
        fun add(v: View, w: Int, weight: Float = 0f) {
            val lp = LinearLayout.LayoutParams(if (weight > 0f) 0 else w, LinearLayout.LayoutParams.MATCH_PARENT, weight)
            lp.setMargins(a.dp(2), 0, a.dp(2), 0)
            view.addView(v, lp)
        }
        add(ibtn("home") { a.goHome() }, a.dp(46))
        add(ibtn("menu") { a.open(MenuActivity::class.java) }, a.dp(42))
        appsRow.orientation = LinearLayout.HORIZONTAL
        appsRow.gravity = Gravity.CENTER_VERTICAL
        view.addView(appsRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        closeAll.gravity = Gravity.CENTER
        closeAll.background = a.pressable(pal.card, 0xFFFF4D4D.toInt(), 12)
        closeAll.setOnClickListener {
            val n = Running.closeAll(a, false)
            a.toast("Closed $n apps")
            appsKey = ""
        }
        closeAll.visibility = View.GONE
        add(closeAll, a.dp(34))
        prevBtn = ibtn("prev") { a.mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        add(prevBtn, a.dp(38))
        playBtn.background = a.pressable(pal.card, pal.accent, 18)
        playBtn.setOnClickListener { a.mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        add(playBtn, a.dp(44))
        nextBtn = ibtn("next") { a.mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        add(nextBtn, a.dp(38))
        prevBtn.visibility = View.GONE; playBtn.visibility = View.GONE; nextBtn.visibility = View.GONE
        art.scaleType = ImageView.ScaleType.CENTER_CROP
        art.visibility = View.GONE
        val artLp = LinearLayout.LayoutParams(a.dp(40), a.dp(40))
        artLp.setMargins(a.dp(6), 0, a.dp(4), 0)
        view.addView(art, artLp)
        val tx = LinearLayout(a)
        tx.orientation = LinearLayout.VERTICAL
        tx.gravity = Gravity.CENTER_VERTICAL
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        artist.maxLines = 1
        artist.ellipsize = TextUtils.TruncateAt.END
        tx.addView(title)
        tx.addView(artist)
        tx.setOnClickListener { a.open(MediaActivity::class.java) }
        add(tx, 0, 1f)
        val clock = TextClock(a)
        clock.format24Hour = "HH:mm"
        clock.format12Hour = "HH:mm"
        clock.textSize = 20f
        clock.setTextColor(pal.text)
        clock.typeface = Typeface.DEFAULT_BOLD
        clock.gravity = Gravity.CENTER
        add(clock, a.dp(64))
        temp.gravity = Gravity.CENTER
        temp.setOnClickListener { a.open(WeatherActivity::class.java) }
        add(temp, a.dp(62))
        obd.gravity = Gravity.CENTER
        obd.background = a.roundBg(pal.card, 10)
        obd.setOnClickListener { a.open(ObdActivity::class.java) }
        add(obd, a.dp(54))
        add(ibtn("mic") { a.startVoice() }, a.dp(44))
    }

    private fun refreshApps() {
        val pk = Running.list(a).take(4)
        val key = pk.joinToString(",")
        if (key == appsKey) return
        appsKey = key
        appsRow.removeAllViews()
        val pm = a.packageManager
        for (p in pk) {
            val img = ImageView(a)
            try { img.setImageDrawable(pm.getApplicationIcon(p)) } catch (e: Exception) { continue }
            img.setPadding(a.dp(3), a.dp(3), a.dp(3), a.dp(3))
            img.setOnClickListener { a.launchPackage(p) }
            val lp = LinearLayout.LayoutParams(a.dp(40), a.dp(40))
            lp.setMargins(a.dp(2), 0, a.dp(2), 0)
            appsRow.addView(img, lp)
        }
        closeAll.visibility = if (pk.isEmpty()) View.GONE else View.VISIBLE
    }

    fun update() {
        refreshApps()
        val live = NowPlaying.active(a)
        val vis = if (live) View.VISIBLE else View.GONE
        prevBtn.visibility = vis; playBtn.visibility = vis; nextBtn.visibility = vis
        val t = if (live) NowPlaying.title(a) else null
        title.text = t ?: ""
        artist.text = if (t != null) (NowPlaying.artist(a) ?: "") else ""
        playBtn.set(if (NowPlaying.playing(a)) "pause" else "play")
        val b = if (live) NowPlaying.art(a) else null
        if (b !== lastArt || (b == null && art.visibility == View.VISIBLE)) {
            lastArt = b
            if (b != null) { art.setImageBitmap(b); art.visibility = View.VISIBLE } else art.visibility = View.GONE
        }
        val cur = Weather.cached(a)
        temp.text = try { if (cur != null) "${Math.round(cur.getJSONObject("current").getDouble("temperature_2m"))}\u00B0" else "" } catch (e: Exception) { "" }
        val on = Obd.connected()
        obd.text = if (on) "OBD \u25CF" else "OBD"
        obd.setTextColor(if (on) 0xFF4CD964.toInt() else pal.sub)
    }
}

/** Every screen: landscape, full screen, themed, optional wallpaper, back header and the bottom bar. */
abstract class BaseActivity : Activity() {
    protected lateinit var pal: Palette
    protected val ui = Handler(Looper.getMainLooper())
    private var palKey = 0
    private lateinit var wallView: ImageView
    private lateinit var dimView: View
    private var bar: BottomBar? = null
    private var lastArt: Bitmap? = null
    private var lastWallMode = ""

    open val screenTitle: String = ""
    open val showBack: Boolean = true
    open val showBar: Boolean = true
    open val isHome: Boolean = false
    open val forceArt: Boolean = false

    abstract fun buildContent(): View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        CarApp.acts.add(this)
        Trip.restore(this)
        pal = Theme.palette(this)
        palKey = pal.bg xor pal.accent xor pal.card
        if (Prefs.get(this).getBoolean("keep_on", true)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        setContentView(buildRoot())
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    private val barTick = object : Runnable {
        override fun run() {
            bar?.update()
            refreshWallpaper(false)
            for (b in battViews) b.text = Battery.text(this@BaseActivity)
            Link.popNote()?.let { showBanner(it) }
            ui.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        OverlayService.homeVisible = true
        applyBrightness()
        mapView?.onResume()
        val p = Theme.palette(this)
        if ((p.bg xor p.accent xor p.card) != palKey) { recreate(); return }
        Gps.start(this)
        refreshWallpaper(true)
        ui.post(barTick)
    }

    override fun onDestroy() {
        CarApp.acts.remove(this)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onPause() {
        ui.removeCallbacksAndMessages(null)
        OverlayService.homeVisible = false
        mapView?.onPause()
        Gps.stop()
        Trip.persist(this)
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        Gps.start(this)
    }

    private fun buildRoot(): View {
        val frame = FrameLayout(this)
        rootFrame = frame
        frame.setBackgroundColor(pal.bg)
        wallView = ImageView(this)
        wallView.scaleType = ImageView.ScaleType.CENTER_CROP
        dimView = View(this)
        frame.addView(wallView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        frame.addView(dimView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        if (showBack) col.addView(buildHeader(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        col.addView(buildContent(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        if (showBar) {
            val b = BottomBar(this, pal)
            bar = b
            col.addView(b.view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)))
        }
        frame.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return frame
    }

    private fun buildHeader(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(8), dp(4), dp(8), dp(4))
        val back = label("\u2039  Back", 17f, pal.text, true)
        back.gravity = Gravity.CENTER
        back.background = pressable(pal.card, pal.accent, 12)
        back.setPadding(dp(16), 0, dp(16), 0)
        back.setOnClickListener { finish() }
        bar.addView(back, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        val t = label(screenTitle, 21f, pal.text, true)
        t.setPadding(dp(14), 0, 0, 0)
        bar.addView(t)
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(makeBattery(16f))
        return bar
    }

    private val battViews = ArrayList<TextView>()
    private var bannerView: TextView? = null

    /** A notification from the S25 slides in at the top for a few seconds. */
    private fun showBanner(n: Link.Note) {
        if (Prefs.get(this).getString("link_banner", "on") == "off") return
        if (bannerView == null) {
            val nv = label("", 15f, pal.text, true)
            nv.setPadding(dp(16), dp(10), dp(16), dp(10))
            nv.background = roundBg(if (pal.dark) 0xF2141A22.toInt() else 0xF2FFFFFF.toInt(), 16)
            nv.elevation = dp(8).toFloat()
            val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            lp.topMargin = dp(10)
            rootFrame.addView(nv, lp)
            bannerView = nv
        }
        val v: TextView = bannerView!!
        v.text = n.app + "\n" + (if (n.title.isNotBlank()) n.title + ": " else "") + n.text
        v.maxLines = 3
        v.alpha = 0f
        v.visibility = View.VISIBLE
        v.translationY = -dp(30).toFloat()
        v.animate().alpha(1f).translationY(0f).setDuration(260).withEndAction {
            v.animate().alpha(0f).setStartDelay(5500).setDuration(400).withEndAction { v.visibility = View.GONE }.start()
        }.start()
    }

    private var liveView: LiveWallView? = null
    private var liveStyle = ""

    fun makeBattery(size: Float = 16f): TextView {
        val t = label(Battery.text(this), size, pal.text, true)
        battViews.add(t)
        return t
    }

    private fun ensureLive(mode: String): LiveWallView {
        val cur = liveView
        if (cur != null && liveStyle == mode) return cur
        if (cur != null) rootFrame.removeView(cur)
        val v = LiveWallView(this, mode, pal.accent, pal.bg, Prefs.get(this).getString("anim", "on") != "off")
        rootFrame.addView(v, 1, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        liveView = v
        liveStyle = mode
        return v
    }

    private var mapView: org.osmdroid.views.MapView? = null
    private lateinit var rootFrame: FrameLayout

    private fun ensureMap(): org.osmdroid.views.MapView {
        mapView?.let { return it }
        val cfg = org.osmdroid.config.Configuration.getInstance()
        cfg.userAgentValue = packageName
        cfg.osmdroidBasePath = File(cacheDir, "osm")
        cfg.osmdroidTileCache = File(cacheDir, "osm/tiles")
        val m = org.osmdroid.views.MapView(this)
        MapStyle.apply(this, m, pal.dark)
        m.setMultiTouchControls(false)
        m.zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
        m.controller.setZoom(16.5)
        m.setOnTouchListener { _, _ -> true }
        rootFrame.addView(m, 1, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        mapView = m
        return m
    }

    private fun dimColor(base: Int, light: Int): Int {
        val k = when (Prefs.get(this).getString("dim", "mid")) { "low" -> 0.5f; "high" -> 1.9f; else -> 1f }
        return if (pal.dark) ((base * k).toInt().coerceIn(0, 0xE0) shl 24) else ((light * k).toInt().coerceIn(0, 0xE0) shl 24) or 0xFFFFFF
    }

    private fun refreshWallpaper(force: Boolean) {
        val p = Prefs.get(this)
        val mode = if (forceArt) "art" else (p.getString("wall", "off") ?: "off")
        val show = mode != "off" && (forceArt || isHome || p.getString("wall_all", "off") == "on")
        if (!show) {
            if (force || lastWallMode != "off") { wallView.setImageDrawable(null); dimView.setBackgroundColor(0) }
            mapView?.visibility = View.GONE
            liveView?.visibility = View.GONE
            lastWallMode = "off"
            return
        }
        if (LiveWallView.ids.contains(mode)) {
            val lv = ensureLive(mode)
            lv.visibility = View.VISIBLE
            mapView?.visibility = View.GONE
            wallView.setImageDrawable(null)
            lastWallMode = mode
            dimView.setBackgroundColor(dimColor(0x30, 0x40))
            return
        }
        liveView?.visibility = View.GONE
        if (mode == "map") {
            val m = ensureMap()
            m.visibility = View.VISIBLE
            wallView.setImageDrawable(GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(pal.accent and 0x00FFFFFF or 0x66000000, pal.bg)))
            if (Trip.hasFix) {
                m.controller.setCenter(org.osmdroid.util.GeoPoint(Trip.lat, Trip.lon))
                m.mapOrientation = if (Trip.speedKmh > 4f) -Trip.bearing else m.mapOrientation
            }
            lastWallMode = mode
            dimView.setBackgroundColor(if (pal.dark) 0x55000000 else 0x33FFFFFF)
            return
        }
        mapView?.visibility = View.GONE
        when (mode) {
            "photo" -> {
                if (force || lastWallMode != mode) {
                    val b = Wall.photo(this)
                    if (b != null) wallView.setImageBitmap(b) else wallView.setImageDrawable(null)
                }
            }
            "art" -> {
                val art = NowPlaying.art(this)
                if (force || lastWallMode != mode || art !== lastArt) {
                    lastArt = art
                    val b = if (art != null) Wall.blur(art) else Wall.photo(this)
                    if (b != null) wallView.setImageBitmap(b) else wallView.setImageDrawable(
                        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(pal.accent and 0x00FFFFFF or 0x66000000, pal.bg)))
                }
            }
            else -> {   // "glow": a soft gradient in the accent colour
                if (force || lastWallMode != mode) {
                    val g = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(pal.accent and 0x00FFFFFF or 0x66000000, pal.bg))
                    wallView.setImageDrawable(g)
                }
            }
        }
        lastWallMode = mode
        dimView.setBackgroundColor(if (pal.dark) 0x88000000.toInt() else 0x66FFFFFF)
    }

    fun applyBrightness() {
        val v = Prefs.get(this).getInt("bright", 100)
        val lp = window.attributes
        lp.screenBrightness = if (v >= 100) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else v / 100f
        window.attributes = lp
    }

    fun open(cls: Class<*>) {
        startActivity(Intent(this, cls))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    /** Straight into Headunit Reloaded (Android Auto). */
    fun projection() {
        startActivity(Intent(this, com.andrerinas.openheadunit.main.MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    fun navigate() {
        for (pkg in listOf("com.waze", "com.google.android.apps.maps")) {
            if (launchPackage(pkg)) return
        }
        safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")), "No navigation app installed. Install Waze or Google Maps.")
    }

    fun goHome() {
        if (this is HomeActivity) return
        val i = Intent(this, HomeActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(i)
    }

    fun startVoice() {
        try {
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a command")
            startActivityForResult(i, 99)
        } catch (e: Exception) {
            toast("No voice recognition on this phone. Install the Google app or a speech service.")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 99 && resultCode == RESULT_OK && data != null) {
            val text = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (text != null) Voice.handle(this, text)
        }
    }
}


/** Car Home's single "Auto-start Android Auto" switch drives Headunit's own auto-start options. */
object AaAuto {
    fun on(c: Context) = Prefs.get(c).getString("aa_autostart", "on") == "on"

    fun set(c: Context, v: Boolean) {
        Prefs.get(c).edit().putString("aa_autostart", if (v) "on" else "off").apply()
        sync(c)
    }

    /** The Mate's USB port is the PhoneLink link to the head unit, so Headunit's own USB handling stays off unless asked for. */
    fun usbOn(c: Context) = Prefs.get(c).getString("hu_usb", "off") == "on"

    fun applyUsb(c: Context) {
        try {
            val cn = android.content.ComponentName(c, "com.andrerinas.openheadunit.app.UsbAttachedActivity")
            c.packageManager.setComponentEnabledSetting(
                cn,
                if (usbOn(c)) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP
            )
        } catch (e: Throwable) { }
    }

    fun sync(c: Context) {
        try { com.andrerinas.openheadunit.utils.Settings(c).dpiPixelDensity = Prefs.get(c).getString("aa_dpi", "200")?.toIntOrNull() ?: 200 } catch (e: Exception) { /* keep old size */ }
        com.andrerinas.openheadunit.HuBridge.keepVideo = Prefs.get(c).getString("aa_keepvideo", "on") == "on"
        applyUsb(c)
        try {
            val s = com.andrerinas.openheadunit.utils.Settings(c)
            val v = on(c)
            s.autoStartOnUsb = v && usbOn(c)
            s.autoStartOnScreenOn = v
            s.autoStartOnBoot = v
        } catch (e: Throwable) { }
    }
}
