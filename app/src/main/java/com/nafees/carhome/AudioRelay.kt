package com.nafees.carhome

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket

/** Catches the sound this phone plays and sends it to Car Home Link on your other phone, which plays it out of its own Bluetooth. Needs Android 10 or newer. */
object AudioRelay {
    @Volatile var active = false
    @Volatile var status = "Off"

    fun stop(c: Context) {
        try { c.stopService(Intent(c, AudioRelayService::class.java)) } catch (e: Exception) { /* not running */ }
        active = false
        status = "Off"
    }
}

/** Invisible screen that asks Android for permission to capture the sound, then starts the relay. */
class AudioRelayAskActivity : Activity() {
    override fun onCreate(b: android.os.Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT < 29) { toast("Needs Android 10 or newer"); finish(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 5)
            return
        }
        ask()
    }

    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) {
        if (g.isNotEmpty() && g[0] == PackageManager.PERMISSION_GRANTED) ask() else { toast("Audio permission is needed"); finish() }
    }

    private fun ask() {
        val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(m.createScreenCaptureIntent(), 6)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 6 && res == RESULT_OK && data != null) {
            val i = Intent(this, AudioRelayService::class.java).putExtra("code", res).putExtra("data", data)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } else toast("Audio sharing was not allowed")
        finish()
    }
}

class AudioRelayService : Service() {
    @Volatile private var run = false
    private var proj: MediaProjection? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i == null || Build.VERSION.SDK_INT < 29) { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("relay", "Audio to phone", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "relay").setContentTitle("Sending sound to your phone").setSmallIcon(android.R.drawable.ic_media_play).build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(78, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(78, n)
        } catch (e: Exception) { AudioRelay.status = "Could not start: ${e.message}"; stopSelf(); return START_NOT_STICKY }
        val data = i.getParcelableExtra<Intent>("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val p = mpm.getMediaProjection(i.getIntExtra("code", Activity.RESULT_OK), data)
        if (p == null) { stopSelf(); return START_NOT_STICKY }
        proj = p
        run = true
        AudioRelay.active = true
        Thread { pump(p) }.start()
        return START_NOT_STICKY
    }

    private fun gateway(): String? {
        val manual = Prefs.get(this).getString("link_ip", "") ?: ""
        if (manual.isNotBlank()) return manual.trim()
        return try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            val g = wm.dhcpInfo.gateway
            if (g == 0) null else "${g and 0xFF}.${(g shr 8) and 0xFF}.${(g shr 16) and 0xFF}.${(g shr 24) and 0xFF}"
        } catch (e: Exception) { null }
    }

    private fun pump(p: MediaProjection) {
        val rate = 44100
        var rec: AudioRecord? = null
        try {
            val cfg = AudioPlaybackCaptureConfiguration.Builder(p)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .addMatchingUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .build()
            val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            rec = AudioRecord.Builder().setAudioPlaybackCaptureConfig(cfg).setAudioFormat(fmt).setBufferSizeInBytes(min * 4).build()
            rec.startRecording()
            val buf = ByteArray(4096)
            while (run) {
                val host = gateway()
                if (host == null) { AudioRelay.status = "Wi-Fi not connected"; Thread.sleep(3000); continue }
                try {
                    val s = Socket()
                    s.connect(InetSocketAddress(host, 8766), 3000)
                    s.tcpNoDelay = true
                    val o = DataOutputStream(s.getOutputStream())
                    o.writeInt(rate); o.writeInt(2)
                    AudioRelay.status = "Sending sound to your phone"
                    while (run) {
                        val n = rec.read(buf, 0, buf.size)
                        if (n > 0) o.write(buf, 0, n) else if (n < 0) break
                    }
                    s.close()
                } catch (e: Exception) {
                    AudioRelay.status = "Waiting for Car Home Link on your phone"
                    Thread.sleep(2000)
                }
            }
        } catch (e: Exception) {
            AudioRelay.status = "Sound capture failed: ${e.message}"
        } finally {
            try { rec?.stop(); rec?.release() } catch (e: Exception) { /* ignore */ }
            AudioRelay.active = false
            stopSelf()
        }
    }

    override fun onDestroy() {
        run = false
        try { proj?.stop() } catch (e: Exception) { /* ignore */ }
        AudioRelay.active = false
        super.onDestroy()
    }
}
