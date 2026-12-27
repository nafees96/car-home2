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

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(14), dp(4), dp(14), dp(10))

        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.gravity = Gravity.CENTER
        info.background = roundBg(pal.card, 16)
        title = label("Nothing playing", 30f, pal.text, true)
        title.gravity = Gravity.CENTER
        title.maxLines = 2
        artist = label("", 20f, pal.sub)
        artist.gravity = Gravity.CENTER
        hint = label("", 13f, pal.sub)
        hint.gravity = Gravity.CENTER
        info.addView(title)
        info.addView(artist)
        info.addView(hint)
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
            } else {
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
