package com.nafees.carhome

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Does nothing by itself. Once the user switches on "notification access" for Car Home, Android lets us read the song title. */
class NowPlayingService : NotificationListenerService()

class MediaActivity : BaseActivity() {
    override val screenTitle = "Music"
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var hint: TextView
    private lateinit var playBtn: TextView
    private lateinit var artView: android.widget.ImageView
    private var lastArt: android.graphics.Bitmap? = null
    private lateinit var seek: android.widget.SeekBar
    private lateinit var posTv: TextView
    private lateinit var durTv: TextView
    private var dragging = false
    private var trackLen = 0L

    private fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(14), dp(4), dp(14), dp(10))

        val info = LinearLayout(this)
        info.orientation = LinearLayout.HORIZONTAL
        info.gravity = Gravity.CENTER_VERTICAL
        info.setPadding(dp(14), dp(10), dp(14), dp(10))
        info.background = roundBg(pal.card, 16)
        artView = android.widget.ImageView(this)
        artView.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        artView.background = roundBg(if (pal.dark) 0x33FFFFFF else 0x22000000, 16)
        info.addView(artView, LinearLayout.LayoutParams(dp(170), dp(170)))
        val textCol = LinearLayout(this)
        textCol.orientation = LinearLayout.VERTICAL
        textCol.gravity = Gravity.CENTER_VERTICAL
        textCol.setPadding(dp(20), 0, 0, 0)
        title = label("Nothing playing", 30f, pal.text, true)
        title.maxLines = 3
        artist = label("", 20f, pal.sub)
        hint = label("", 13f, pal.sub)
        textCol.addView(title)
        textCol.addView(artist)
        textCol.addView(hint)
        info.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val ilp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.2f)
        ilp.bottomMargin = dp(8)
        root.addView(info, ilp)

        val controls = LinearLayout(this)
        controls.orientation = LinearLayout.HORIZONTAL
        playBtn = bigButton("\u25B6", 1.4f) { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        controls.addView(bigButton("\u23EE", 1f) { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, btnLp(1f))
        controls.addView(playBtn, btnLp(1.4f))
        controls.addView(bigButton("\u23ED", 1f) { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }, btnLp(1f))
        controls.addView(bigButton("\uD83D\uDD09", 1f) { volume(AudioManager.ADJUST_LOWER) }, btnLp(1f))
        controls.addView(bigButton("\uD83D\uDD0A", 1f) { volume(AudioManager.ADJUST_RAISE) }, btnLp(1f))
        root.addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val seekRow = LinearLayout(this)
        seekRow.orientation = LinearLayout.HORIZONTAL
        seekRow.gravity = Gravity.CENTER_VERTICAL
        seekRow.setPadding(dp(6), 0, dp(6), 0)
        posTv = label("0:00", 15f, pal.sub)
        durTv = label("0:00", 15f, pal.sub)
        seek = android.widget.SeekBar(this)
        seek.max = 1000
        seek.progressTintList = android.content.res.ColorStateList.valueOf(pal.accent)
        seek.thumbTintList = android.content.res.ColorStateList.valueOf(pal.accent)
        seek.setPadding(dp(18), dp(10), dp(18), dp(10))
        seek.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser && trackLen > 0) posTv.text = fmt(trackLen * p / 1000L)
            }
            override fun onStartTrackingTouch(sb: android.widget.SeekBar?) { dragging = true }
            override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {
                dragging = false
                val c = controller()
                if (c != null && trackLen > 0 && sb != null) c.transportControls.seekTo(trackLen * sb.progress / 1000L)
            }
        })
        seekRow.addView(posTv)
        seekRow.addView(seek, LinearLayout.LayoutParams(0, dp(46), 1f))
        seekRow.addView(durTv)
        root.addView(seekRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))

        val more = LinearLayout(this)
        more.orientation = LinearLayout.HORIZONTAL
        more.addView(bigButton("\uD83D\uDD07 Mute", 1f, 20f) { toggleMute() }, btnLp(1f))
        more.addView(bigButton("\uD83D\uDD00 Output", 1f, 20f) {
            safeStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Open Bluetooth settings yourself")
        }, btnLp(1f))
        root.addView(more, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(68)))

        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.addView(bigButton("Open music app", 1f, 16f) { openMusicApp() }, btnLp(1f))
        bottom.addView(bigButton("Show song titles", 1f, 16f) {
            safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Open Settings > Notification access yourself")
        }, btnLp(1f))
        root.addView(bottom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)))
        return root
    }

    private fun btnLp(w: Float): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, w)
        lp.setMargins(dp(4), dp(4), dp(4), dp(4))
        return lp
    }

    private fun bigButton(text: String, w: Float, size: Float = 34f, onClick: () -> Unit): TextView {
        val b = label(text, size, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 16)
        b.isClickable = true
        b.setOnClickListener { onClick() }
        return b
    }

    private fun seekBy(deltaMs: Long) {
        val c = controller()
        if (c == null) { toast("Nothing playing"); return }
        val st = c.playbackState
        if (st == null) return
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING) {
            pos += ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        }
        val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        var target = (pos + deltaMs).coerceAtLeast(0L)
        if (dur > 0L) target = target.coerceAtMost(dur - 500L)
        c.transportControls.seekTo(target)
    }

    private fun toggleMute() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
        } else {
            @Suppress("DEPRECATION")
            am.setStreamMute(AudioManager.STREAM_MUSIC, !(am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0))
        }
    }

    private fun volume(dir: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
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

    private fun controller(): MediaController? = try {
        val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        msm.getActiveSessions(ComponentName(this, NowPlayingService::class.java)).firstOrNull()
    } catch (e: SecurityException) {
        null
    } catch (e: Exception) {
        null
    }

    private fun notificationAccessOn(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(packageName)
    }

    private val tick = object : Runnable {
        override fun run() {
            val c = controller()
            if (c != null) {
                val md = c.metadata
                title.text = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Playing"
                artist.text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
                playBtn.text = if (c.playbackState?.state == PlaybackState.STATE_PLAYING) "\u23F8" else "\u25B6"
                hint.text = ""
                val st = c.playbackState
                trackLen = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                if (st != null && trackLen > 0 && !dragging) {
                    var pos = st.position
                    if (st.state == PlaybackState.STATE_PLAYING) pos += ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
                    pos = pos.coerceIn(0L, trackLen)
                    seek.progress = (pos * 1000L / trackLen).toInt()
                    posTv.text = fmt(pos)
                    durTv.text = fmt(trackLen)
                }
                seek.isEnabled = trackLen > 0
                val b = NowPlaying.art(this@MediaActivity)
                if (b !== lastArt) { lastArt = b; if (b != null) artView.setImageBitmap(b) else artView.setImageDrawable(null) }
            } else {
                if (lastArt != null) { lastArt = null; artView.setImageDrawable(null) }
                seek.progress = 0; posTv.text = "0:00"; durTv.text = "0:00"
                title.text = "Nothing playing"
                artist.text = ""
                hint.text = if (notificationAccessOn()) "Start music in your music app" else "Tap \"Show song titles\" and switch on Car Home to see what is playing"
            }
            ui.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        ui.post(tick)
    }
}
