package com.nafees.carhome.link

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket

/**
 * Runs on the S25. Once "notification access" is on, Android keeps this alive. It listens on port 8765;
 * Car Home on the Mate connects over the S25's hotspot and receives notifications, music info and battery,
 * and can send play/pause/next/previous/seek and answer/decline.
 */
class LinkListener : NotificationListenerService() {
    private val h = Handler(Looper.getMainLooper())
    private var server: ServerSocket? = null
    @Volatile private var out: PrintWriter? = null
    @Volatile private var client: Socket? = null
    private var controller: MediaController? = null
    private var lastArtKey = ""
    private var ticks = 0
    private var started = false

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { pickController(it) }

    private val controllerCb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { sendMedia(true) }
        override fun onPlaybackStateChanged(state: PlaybackState?) { sendMedia(false) }
    }

    private val batteryRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { sendBattery() }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        if (started) return
        started = true
        startServer()
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val cn = ComponentName(this, LinkListener::class.java)
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn)
            pickController(msm.getActiveSessions(cn))
        } catch (e: Exception) { /* no access yet */ }
        registerReceiver(batteryRx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        h.post(tick)
    }

    override fun onListenerDisconnected() {
        started = false
        h.removeCallbacksAndMessages(null)
        try { unregisterReceiver(batteryRx) } catch (e: Exception) { /* not registered */ }
        try { server?.close() } catch (e: Exception) { /* closed */ }
        try { client?.close() } catch (e: Exception) { /* closed */ }
        super.onListenerDisconnected()
    }

    private val tick = object : Runnable {
        override fun run() {
            ticks++
            if (out != null) {
                if (ticks % 5 == 0) { sendBattery(); sendMedia(false) }   // also keeps the link from timing out
            }
            h.postDelayed(this, 1000)
        }
    }

    // ---- server -------------------------------------------------------------------------------

    /** Plays sound sent by Car Home on the other phone, so it leaves through this phone's Bluetooth. */
    private fun startAudioServer() {
        Thread {
            try {
                val ss = ServerSocket(8766)
                while (!ss.isClosed) {
                    val s = ss.accept()
                    Thread { playStream(s) }.start()
                }
            } catch (e: Exception) { /* stopped */ }
        }.start()
    }

    private fun playStream(s: Socket) {
        var track: android.media.AudioTrack? = null
        try {
            val i = java.io.DataInputStream(s.getInputStream())
            val rate = i.readInt()
            val ch = if (i.readInt() == 1) android.media.AudioFormat.CHANNEL_OUT_MONO else android.media.AudioFormat.CHANNEL_OUT_STEREO
            val min = android.media.AudioTrack.getMinBufferSize(rate, ch, android.media.AudioFormat.ENCODING_PCM_16BIT)
            track = android.media.AudioTrack.Builder()
                .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(android.media.AudioFormat.Builder().setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(ch).build())
                .setBufferSizeInBytes(min * 4)
                .build()
            track.play()
            val buf = ByteArray(4096)
            while (true) {
                val n = i.read(buf)
                if (n < 0) break
                // if we fall far behind, drop the backlog instead of drifting out of step
                if (s.getInputStream().available() > 64 * 1024) { i.skip(s.getInputStream().available().toLong()); continue }
                track.write(buf, 0, n)
            }
        } catch (e: Exception) { /* stream ended */ }
        try { track?.stop(); track?.release() } catch (e: Exception) { /* ignore */ }
        try { s.close() } catch (e: Exception) { /* ignore */ }
    }

    private fun startServer() {
        startAudioServer()
        Thread {
            try {
                val ss = ServerSocket(8765)
                server = ss
                while (!ss.isClosed) {
                    val s = ss.accept()
                    try { client?.close() } catch (e: Exception) { /* old client gone */ }
                    client = s
                    s.tcpNoDelay = true
                    val w = PrintWriter(s.getOutputStream(), true)
                    out = w
                    Thread { serve(s, w) }.start()
                }
            } catch (e: Exception) { /* stopped */ }
        }.start()
    }

    private fun serve(s: Socket, w: PrintWriter) {
        try {
            val name = (Build.MODEL ?: "Phone")
            w.println(JSONObject().put("t", "hello").put("name", name).put("bat", battery()).put("chg", charging()).toString())
            h.post {
                lastArtKey = ""
                sendMedia(true)
                try {
                    for (sbn in activeNotifications ?: emptyArray()) pushNote(sbn, true)
                } catch (e: Exception) { /* not ready */ }
            }
            val rd = BufferedReader(InputStreamReader(s.getInputStream(), "UTF-8"))
            while (true) {
                val line = rd.readLine() ?: break
                try { command(JSONObject(line)) } catch (e: Exception) { /* ignore bad line */ }
            }
        } catch (e: Exception) { /* dropped */ }
        if (client === s) { out = null; client = null }
        try { s.close() } catch (e: Exception) { /* closed */ }
    }

    private fun send(j: JSONObject) {
        val w = out ?: return
        Thread { try { synchronized(w) { w.println(j.toString()) } } catch (e: Exception) { /* dropped */ } }.start()
    }

    // ---- commands from the Mate --------------------------------------------------------------

    private fun command(j: JSONObject) {
        val tc = controller?.transportControls
        when (j.optString("c")) {
            "play" -> tc?.play()
            "pause" -> tc?.pause()
            "next" -> tc?.skipToNext()
            "prev" -> tc?.skipToPrevious()
            "seek" -> tc?.seekTo(j.optLong("v"))
            "answer" -> telecom(true)
            "reject" -> telecom(false)
        }
    }

    private fun telecom(answer: Boolean) {
        try {
            if (checkSelfPermission("android.permission.ANSWER_PHONE_CALLS") != PackageManager.PERMISSION_GRANTED) return
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            if (answer) { if (Build.VERSION.SDK_INT >= 26) tm.acceptRingingCall() }
            else if (Build.VERSION.SDK_INT >= 28) tm.endCall()
        } catch (e: Exception) { /* not allowed */ }
    }

    // ---- notifications ------------------------------------------------------------------------

    private fun pushNote(sbn: StatusBarNotification, quiet: Boolean) {
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName) return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val isCall = n.category == Notification.CATEGORY_CALL
        if (isCall) send(JSONObject().put("t", "call").put("state", "ringing"))
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0 && !isCall) return
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        if (title.isBlank() && text.isBlank()) return
        val app = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() } catch (e: Exception) { sbn.packageName }
        send(JSONObject().put("t", "notif").put("id", sbn.key).put("app", app).put("title", title).put("text", text)
            .put("time", sbn.postTime).put("quiet", quiet))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) { pushNote(sbn, false) }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        send(JSONObject().put("t", "notif_rm").put("id", sbn.key))
        if (sbn.notification?.category == Notification.CATEGORY_CALL) send(JSONObject().put("t", "call").put("state", "idle"))
    }

    // ---- media and battery --------------------------------------------------------------------

    private fun pickController(list: List<MediaController>?) {
        val c = list?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list?.firstOrNull()
        if (c?.sessionToken == controller?.sessionToken) return
        try { controller?.unregisterCallback(controllerCb) } catch (e: Exception) { /* none */ }
        controller = c
        c?.registerCallback(controllerCb, h)
        lastArtKey = ""
        sendMedia(true)
    }

    private fun sendMedia(withArt: Boolean) {
        val c = controller
        if (c == null || c.metadata == null) { send(JSONObject().put("t", "nomedia")); return }
        val md = c.metadata!!
        val st = c.playbackState
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        val j = JSONObject().put("t", "media").put("title", title).put("artist", artist)
            .put("playing", st?.state == PlaybackState.STATE_PLAYING)
            .put("pos", st?.position ?: 0L).put("dur", md.getLong(MediaMetadata.METADATA_KEY_DURATION))
        val key = "$title|$artist"
        if (withArt || key != lastArtKey) {
            lastArtKey = key
            val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            j.put("art", if (bmp == null) "" else encode(bmp))
        }
        send(j)
    }

    private fun encode(b: Bitmap): String {
        val s = 320
        val k = minOf(1f, s.toFloat() / maxOf(b.width, b.height))
        val sm = if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true) else b
        val bo = ByteArrayOutputStream()
        sm.compress(Bitmap.CompressFormat.JPEG, 75, bo)
        return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
    }

    private fun battery(): Int {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1
        val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (l < 0) -1 else l * 100 / s
    }

    private fun charging(): Boolean {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun sendBattery() { send(JSONObject().put("t", "bat").put("bat", battery()).put("chg", charging())) }
}
