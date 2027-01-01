package com.nafees.carhome

import android.Manifest
import android.app.AlertDialog
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.*

/** Plays videos stored on the phone. Pauses while driving (can be switched off in Settings). */
class VideoActivity : BaseActivity() {
    override val showBack = false
    override val showBar = false
    override val screenTitle = "Video"

    private class V(val uri: Uri, val name: String, val ms: Long)

    private lateinit var root: FrameLayout
    private var vv: VideoView? = null
    private var lock: TextView? = null
    private var seek: SeekBar? = null
    private var posTv: TextView? = null
    private var playBtn: TextView? = null
    private var drag = false

    private fun fmt(ms: Int): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

    override fun buildContent(): View {
        root = FrameLayout(this)
        showList()
        return root
    }

    private fun perm() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun showList() {
        stopPlayer()
        root.removeAllViews()
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(10), dp(14), dp(6))
        val top = LinearLayout(this)
        top.gravity = Gravity.CENTER_VERTICAL
        val back = IconView(this, "back", pal.text)
        back.setOnClickListener { finish() }
        top.addView(back, LinearLayout.LayoutParams(dp(40), dp(40)))
        top.addView(label("Videos", 22f, pal.text, true).also { it.setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val yt = label("YouTube", 14f, pal.text, true)
        yt.setPadding(dp(14), dp(7), dp(14), dp(7))
        yt.background = roundBg(pal.card, 18)
        yt.setOnClickListener { if (isInstalled("com.google.android.youtube")) launchPackage("com.google.android.youtube") else openUrl("https://m.youtube.com") }
        top.addView(yt)
        val side = label("YouTube beside", 14f, pal.text, true)
        side.setPadding(dp(14), dp(7), dp(14), dp(7))
        side.background = roundBg(pal.card, 18)
        side.setOnClickListener { youtubeBeside() }
        top.addView(side, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = dp(8) })
        val link = label("Open link", 14f, pal.text, true)
        link.setPadding(dp(14), dp(7), dp(14), dp(7))
        link.background = roundBg(pal.card, 18)
        link.setOnClickListener { askLink() }
        top.addView(link, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = dp(8) })
        col.addView(top, LinearLayout.LayoutParams(-1, dp(46)))

        if (checkSelfPermission(perm()) != PackageManager.PERMISSION_GRANTED) {
            val b = label("Allow Car Home to see videos on this phone", 16f, pal.text, true)
            b.gravity = Gravity.CENTER
            b.background = roundBg(pal.accent, 16)
            b.setTextColor(if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt())
            b.setOnClickListener { requestPermissions(arrayOf(perm()), 77) }
            col.addView(b, LinearLayout.LayoutParams(-1, dp(64)).also { it.topMargin = dp(30) })
        } else {
            val vids = query()
            if (vids.isEmpty()) {
                col.addView(label("No videos found on this phone. Use YouTube or Open link above.", 16f, pal.sub).also { it.gravity = Gravity.CENTER; it.setPadding(0, dp(40), 0, 0) })
            } else {
                val sv = ScrollView(this)
                val grid = GridLayout(this)
                grid.columnCount = 3
                for (v in vids) {
                    val cell = LinearLayout(this)
                    cell.orientation = LinearLayout.VERTICAL
                    cell.background = roundBg(pal.card, 14)
                    cell.setPadding(dp(6), dp(6), dp(6), dp(6))
                    val img = ImageView(this)
                    img.scaleType = ImageView.ScaleType.CENTER_CROP
                    cell.addView(img, LinearLayout.LayoutParams(-1, dp(96)))
                    Thread {
                        val bmp = try {
                            if (Build.VERSION.SDK_INT >= 29) contentResolver.loadThumbnail(v.uri, android.util.Size(320, 180), null) else null
                        } catch (e: Exception) { null }
                        if (bmp != null) runOnUiThread { img.setImageBitmap(bmp) }
                    }.start()
                    val t = label(v.name, 13f, pal.text, true)
                    t.maxLines = 2
                    t.ellipsize = android.text.TextUtils.TruncateAt.END
                    cell.addView(t)
                    cell.addView(label(fmt(v.ms.toInt()), 11f, pal.sub))
                    cell.setOnClickListener { play(v.uri) }
                    cell.pressScale()
                    val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f))
                    lp.width = 0
                    lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                    grid.addView(cell, lp)
                }
                sv.addView(grid)
                col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
            }
        }
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
    }

    private fun query(): List<V> {
        val out = ArrayList<V>()
        try {
            val proj = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME, MediaStore.Video.Media.DURATION)
            contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, proj, null, null, MediaStore.Video.Media.DATE_ADDED + " DESC")?.use { c ->
                while (c.moveToNext() && out.size < 120) {
                    val id = c.getLong(0)
                    out.add(V(ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id), c.getString(1) ?: "Video", c.getLong(2)))
                }
            }
        } catch (e: Exception) { }
        return out
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 77) showList()
    }

    private fun askLink() {
        val et = EditText(this)
        et.hint = "https://... (direct video link)"
        AlertDialog.Builder(this).setTitle("Open a video link").setView(et).setPositiveButton("Play") { _, _ ->
            val u = et.text.toString().trim()
            if (u.isNotEmpty()) {
                val uri = Uri.parse(if (u.startsWith("http")) u else "https://$u")
                if (u.endsWith(".mp4") || u.endsWith(".m3u8") || u.endsWith(".webm") || u.endsWith(".mkv")) play(uri) else openUrl(uri.toString())
            }
        }.setNegativeButton("Cancel", null).show()
    }

    private fun openUrl(u: String) = safeStart(Intent(Intent.ACTION_VIEW, Uri.parse(u)), "No browser found")

    private fun play(uri: Uri) {
        root.removeAllViews()
        root.setBackgroundColor(0xFF000000.toInt())
        val v = VideoView(this)
        vv = v
        root.addView(v, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(0xAA000000.toInt())
        bar.setPadding(dp(12), dp(4), dp(12), dp(4))
        fun btn(t: String, f: () -> Unit): TextView {
            val b = label(t, 22f, 0xFFFFFFFF.toInt(), true)
            b.gravity = Gravity.CENTER
            b.setOnClickListener { f() }
            return b
        }
        bar.addView(btn("\u2190") { showList() }, LinearLayout.LayoutParams(dp(50), dp(44)))
        val pb = btn("\u23F8") {
            if (v.isPlaying) v.pause() else v.start()
        }
        playBtn = pb
        bar.addView(pb, LinearLayout.LayoutParams(dp(50), dp(44)))
        val p = label("0:00", 13f, 0xFFFFFFFF.toInt())
        posTv = p
        bar.addView(p)
        val sb = SeekBar(this)
        sb.max = 1000
        seek = sb
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, pr: Int, fromUser: Boolean) { if (fromUser && v.duration > 0) p.text = fmt(v.duration * pr / 1000) }
            override fun onStartTrackingTouch(s: SeekBar?) { drag = true }
            override fun onStopTrackingTouch(s: SeekBar?) { drag = false; if (v.duration > 0 && s != null) v.seekTo(v.duration * s.progress / 1000) }
        })
        bar.addView(sb, LinearLayout.LayoutParams(0, dp(40), 1f))
        root.addView(bar, FrameLayout.LayoutParams(-1, dp(52), Gravity.BOTTOM))
        val l = label("Paused while driving", 20f, 0xFFFFFFFF.toInt(), true)
        l.gravity = Gravity.CENTER
        l.setBackgroundColor(0xE6000000.toInt())
        l.visibility = View.GONE
        lock = l
        root.addView(l, FrameLayout.LayoutParams(-1, -1))
        v.setOnPreparedListener { it.isLooping = false }
        v.setVideoURI(uri)
        v.start()
        ui.post(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            val v = vv ?: return
            val driving = (Prefs.get(this@VideoActivity).getString("video_lock", "on") == "on") && Trip.shownKmh() > 8f
            if (driving) { if (v.isPlaying) v.pause(); lock?.visibility = View.VISIBLE } else lock?.visibility = View.GONE
            playBtn?.text = if (v.isPlaying) "\u23F8" else "\u25B6"
            val d = v.duration
            if (d > 0 && !drag) { seek?.progress = (v.currentPosition.toLong() * 1000 / d).toInt(); posTv?.text = fmt(v.currentPosition) }
            ui.postDelayed(this, 500)
        }
    }

    private fun stopPlayer() {
        ui.removeCallbacks(tick)
        try { vv?.stopPlayback() } catch (e: Exception) { }
        vv = null
        root.setBackgroundColor(0)
    }

    /** Opens YouTube in the other half of a split screen so it keeps playing while Android Auto or the map is on the first half. */
    private fun youtubeBeside() {
        val pkg = "com.google.android.youtube"
        if (!isInMultiWindowMode) {
            toast("Split the screen first: open Recents, tap this app's icon, choose Split screen. Then tap this again.")
            return
        }
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://m.youtube.com"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        try { startActivity(i) } catch (e: Exception) { toast("Could not open YouTube") }
    }

    override fun onPause() { super.onPause(); try { vv?.pause() } catch (e: Exception) { } }
    override fun onDestroy() { stopPlayer(); super.onDestroy() }
}
