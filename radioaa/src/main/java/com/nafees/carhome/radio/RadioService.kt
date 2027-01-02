package com.nafees.carhome.radio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.MediaBrowserServiceCompat

/** The radio as Android Auto sees it: a media app with Favourites and All Cape stations. Also plays for the phone screen. */
class RadioService : MediaBrowserServiceCompat() {
    private lateinit var session: MediaSessionCompat
    private var player: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())
    private var current: St? = null
    private var gen = 0
    private var retries = 0
    private var state = PlaybackStateCompat.STATE_STOPPED
    private var note = ""
    private var focusReq: AudioFocusRequest? = null
    private lateinit var am: AudioManager

    override fun onCreate() {
        super.onCreate()
        am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        session = MediaSessionCompat(this, "CapeRadio")
        session.setCallback(object : MediaSessionCompat.Callback() {
            override fun onPlayFromMediaId(id: String?, extras: Bundle?) { id?.let { Stations.find(this@RadioService, it)?.let { s -> play(s) } } }
            override fun onPlay() { (current ?: Stations.load(this@RadioService).firstOrNull())?.let { play(it) } }
            override fun onPause() { stopRadio() }
            override fun onStop() { stopRadio() }
            override fun onSkipToNext() { step(1) }
            override fun onSkipToPrevious() { step(-1) }
            override fun onCustomAction(action: String?, extras: Bundle?) {
                if (action == "fav") { current?.let { Stations.toggleFav(this@RadioService, it.id) }; publish(); notifyChildrenChanged("fav") }
            }
        })
        session.isActive = true
        sessionToken = session.sessionToken
        publish()
        Thread { Stations.ensurePresets(this); main.post { notifyChildrenChanged("all"); notifyChildrenChanged("fav") } }.start()
    }

    override fun onGetRoot(pkg: String, uid: Int, hints: Bundle?) = BrowserRoot("root", null)

    private fun item(id: String, title: String, sub: String, browsable: Boolean, logo: String? = null): MediaBrowserCompat.MediaItem {
        val d = MediaDescriptionCompat.Builder().setMediaId(id).setTitle(title).setSubtitle(sub).also { b -> logo?.takeIf { it.startsWith("http") }?.let { b.setIconUri(android.net.Uri.parse(it)) } }.build()
        return MediaBrowserCompat.MediaItem(d, if (browsable) MediaBrowserCompat.MediaItem.FLAG_BROWSABLE else MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)
    }

    private fun stationItems(list: List<St>, star: Boolean) = list.map {
        item(it.id, (if (star && Stations.isFav(this, it.id)) "\u2605 " else "") + (if (it.freq.isNotEmpty()) it.freq + "  " else "") + it.name, "Live", false, it.logo)
    }.toMutableList()

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowserCompat.MediaItem>>) {
        val all = Stations.load(this)
        when (parentId) {
            "root" -> result.sendResult(mutableListOf(
                item("fav", "\u2605 Favourites", "Your saved stations", true),
                item("all", "Western Cape stations", "${all.size} stations", true)
            ))
            "fav" -> {
                val f = Stations.favourites(this)
                result.sendResult(stationItems(all.filter { it.id in f }, false))
            }
            "all" -> result.sendResult(stationItems(all, true))
            else -> result.sendResult(mutableListOf())
        }
    }

    private fun step(d: Int) {
        val all = Stations.load(this)
        val f = Stations.favourites(this)
        val list = all.filter { it.id in f }.ifEmpty { all }
        val i = list.indexOfFirst { it.id == current?.id }
        play(list[((if (i < 0) 0 else i) + d + list.size) % list.size])
    }

    private fun play(s: St) {
        killPlayer()
        gen++
        current = s
        retries = 0
        Thread { if (Logos.get(this, s) != null) main.post { if (current?.id == s.id) publish() } }.start()
        if (!focus()) { note = "Another app is using the audio"; state = PlaybackStateCompat.STATE_ERROR; publish(); return }
        go(gen, false)
    }

    private fun go(g: Int, refresh: Boolean) {
        val s = current ?: return
        state = PlaybackStateCompat.STATE_BUFFERING
        publish()
        startForegroundSafe()
        Thread {
            var url = s.url
            if (url.isBlank() || refresh) {
                val u = Stations.lookup(s.name, s.freq)
                if (u != null) url = u.url
            }
            main.post {
                if (g != gen) return@post
                if (url.isBlank()) { fail(g, "Could not find the stream"); return@post }
                try {
                    val p = MediaPlayer()
                    p.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build())
                    p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
                    p.setDataSource(url)
                    p.setOnPreparedListener { it.start(); state = PlaybackStateCompat.STATE_PLAYING; note = ""; retries = 0; publish() }
                    p.setOnErrorListener { _, _, _ -> fail(g, "Connection lost"); true }
                    p.setOnCompletionListener { fail(g, "Stream ended") }
                    p.prepareAsync()
                    player = p
                } catch (e: Exception) { fail(g, "Could not play") }
            }
        }.start()
    }

    private fun fail(g: Int, why: String) {
        if (g != gen) return
        killPlayer()
        if (retries >= 8) { state = PlaybackStateCompat.STATE_ERROR; note = "$why. Pick the station again"; publish(); return }
        retries++
        state = PlaybackStateCompat.STATE_BUFFERING
        note = "$why, reconnecting"
        publish()
        main.postDelayed({ if (g == gen) go(g, retries >= 2) }, (2000L * retries).coerceAtMost(10000L))
    }

    private fun killPlayer() {
        try { player?.stop() } catch (e: Exception) { /* not started */ }
        try { player?.release() } catch (e: Exception) { /* gone */ }
        player = null
    }

    private fun stopRadio() {
        gen++
        killPlayer()
        state = PlaybackStateCompat.STATE_STOPPED
        note = ""
        publish()
        try { stopForeground(true) } catch (e: Exception) { /* not foreground */ }
        abandon()
    }

    private fun focus(): Boolean {
        val r = if (Build.VERSION.SDK_INT >= 26) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener { ch -> if (ch == AudioManager.AUDIOFOCUS_LOSS) main.post { stopRadio() } else if (ch == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) main.post { player?.setVolume(0.2f, 0.2f) } else if (ch == AudioManager.AUDIOFOCUS_GAIN) main.post { player?.setVolume(1f, 1f) } }
                .build()
            focusReq = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        return r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandon() {
        if (Build.VERSION.SDK_INT >= 26) focusReq?.let { am.abandonAudioFocusRequest(it) }
    }

    private fun publish() {
        val s = current
        val fav = s != null && Stations.isFav(this, s.id)
        val b = PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_STOP or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID)
            .setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1f)
            .addCustomAction(PlaybackStateCompat.CustomAction.Builder("fav", if (fav) "Remove favourite" else "Favourite", if (fav) R.drawable.ic_star else R.drawable.ic_star_border).build())
        if (state == PlaybackStateCompat.STATE_ERROR) b.setErrorMessage(PlaybackStateCompat.ERROR_CODE_APP_ERROR, note)
        session.setPlaybackState(b.build())
        val art = s?.let { Logos.cached(this, it) }
        session.setMetadata(MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, s?.id ?: "")
            .also { b -> if (art != null) { b.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art); b.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, art) } }
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, if (s == null) "Cape Radio" else (if (s.freq.isNotEmpty()) s.freq + "  " else "") + s.name)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, if (note.isNotEmpty()) note else "Live")
            .build())
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("radio", "Radio", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(this, "radio")
            .setContentTitle("Cape Radio")
            .setContentText(current?.name ?: "")
            .setSmallIcon(R.drawable.ic_note)
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setMediaSession(session.sessionToken))
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(11, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(11, n)
        } catch (e: Exception) { /* plays anyway */ }
    }

    override fun onDestroy() {
        gen++
        killPlayer()
        session.release()
        super.onDestroy()
    }
}
