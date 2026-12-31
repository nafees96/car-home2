package com.nafees.carhome

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

/** A slim bar that floats over other apps (Headunit Reloaded, Waze...): home, open apps, close all, music. Needs "display over other apps". */
class OverlayService : Service() {
    companion object {
        @Volatile var homeVisible = false
        /** Set when the car is switched off / the app is closed, so nothing brings the bar back until Car Home is opened again. */
        @Volatile var suppressed = false

        fun canDraw(c: Context): Boolean = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)

        fun sync(c: Context) {
            val want = !suppressed && Prefs.get(c).getString("overlay_bar", "off") == "on" && canDraw(c)
            val i = Intent(c, OverlayService::class.java)
            if (want) {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
            } else c.stopService(i)
        }

        fun askPermission(c: Context) {
            c.safeStart(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)), "Open Settings > Apps > Special access > Display over other apps yourself")
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var bar: LinearLayout? = null
    private var appsRow: LinearLayout? = null
    private var appsKey = ""
    private lateinit var playIc: IconView
    private lateinit var prevIc: IconView
    private lateinit var nextIc: IconView
    private lateinit var title: TextView
    private var pal: Palette? = null
    private var collapsed = false
    private var winLp: WindowManager.LayoutParams? = null
    private lateinit var minBtn: TextView

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("bar", "App bar", NotificationManager.IMPORTANCE_MIN))
            val n = Notification.Builder(this, "bar").setContentTitle("Car Home app bar").setSmallIcon(android.R.drawable.ic_menu_compass).build()
            try {
                if (Build.VERSION.SDK_INT >= 34) startForeground(77, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                else startForeground(77, n)
            } catch (e: Exception) { stopSelf(); return }
        }
        build()
    }

    private fun build() {
        if (!canDraw(this)) { stopSelf(); return }
        val p = Theme.palette(this)
        pal = p
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val b = LinearLayout(this)
        b.orientation = LinearLayout.HORIZONTAL
        b.gravity = Gravity.CENTER_VERTICAL
        b.setBackgroundColor(if (p.dark) 0xF2101620.toInt() else 0xF2FFFFFF.toInt())
        b.setPadding(dp(8), dp(2), dp(8), dp(2))
        fun ic(kind: String, onClick: () -> Unit): IconView {
            val v = IconView(this, kind, p.text)
            v.background = pressable(0x00000000, p.accent, 12)
            v.setOnClickListener { onClick() }
            b.addView(v, LinearLayout.LayoutParams(dp(44), dp(40)))
            return v
        }
        minBtn = TextView(this)
        minBtn.text = "\u2304"
        minBtn.textSize = 22f
        minBtn.gravity = Gravity.CENTER
        minBtn.setTextColor(p.sub)
        minBtn.setOnClickListener { setCollapsed(!collapsed) }
        b.addView(minBtn, LinearLayout.LayoutParams(dp(40), dp(40)))
        ic("home") {
            val i = Intent(this, HomeActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(i)
        }
        val ar = LinearLayout(this)
        ar.orientation = LinearLayout.HORIZONTAL
        appsRow = ar
        b.addView(ar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        val x = ic("close") { val n = Running.closeAll(this, false); toast("Closed $n apps") }
        x.alpha = 0.8f
        b.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        prevIc = ic("prev") { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        playIc = ic("play") { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        nextIc = ic("next") { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        title = TextView(this)
        title.setTextColor(p.text)
        title.textSize = 13f
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        title.setPadding(dp(8), 0, dp(8), 0)
        b.addView(title, LinearLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT))
        val clock = TextClock(this)
        clock.format24Hour = "HH:mm"; clock.format12Hour = "HH:mm"
        clock.textSize = 18f
        clock.setTextColor(p.text)
        clock.typeface = android.graphics.Typeface.DEFAULT_BOLD
        b.addView(clock)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, dp(46),
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM
        winLp = lp
        try { wm.addView(b, lp) } catch (e: Exception) { stopSelf(); return }
        bar = b
        if (Prefs.get(this).getBoolean("overlay_min", false)) setCollapsed(true)
        h.post(tick)
    }

    /** Shrinks the bar to one small handle in the corner, or opens it again. */
    private fun setCollapsed(on: Boolean) {
        val b = bar ?: return
        val lp = winLp ?: return
        collapsed = on
        Prefs.get(this).edit().putBoolean("overlay_min", on).apply()
        for (i in 0 until b.childCount) { val v = b.getChildAt(i); if (v !== minBtn) v.visibility = if (on) View.GONE else View.VISIBLE }
        minBtn.text = if (on) "\u2303" else "\u2304"
        lp.width = if (on) WindowManager.LayoutParams.WRAP_CONTENT else WindowManager.LayoutParams.MATCH_PARENT
        lp.gravity = if (on) (Gravity.BOTTOM or Gravity.START) else Gravity.BOTTOM
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(b, lp) } catch (e: Exception) { }
        appsKey = ""
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private val tick = object : Runnable {
        override fun run() {
            val b = bar ?: return
            // the bar is hidden while Car Home itself is in front (it has its own bar)
            b.visibility = if (homeVisible) View.GONE else View.VISIBLE
            if (collapsed) { h.postDelayed(this, 1500); return }
            val live = NowPlaying.active(this@OverlayService)
            val v = if (live) View.VISIBLE else View.GONE
            prevIc.visibility = v; playIc.visibility = v; nextIc.visibility = v; title.visibility = v
            if (live) {
                playIc.set(if (NowPlaying.playing(this@OverlayService)) "pause" else "play")
                title.text = NowPlaying.title(this@OverlayService) ?: ""
            }
            val pk = Running.list(this@OverlayService).take(5)
            val key = pk.joinToString(",")
            if (key != appsKey) {
                appsKey = key
                val ar = appsRow ?: return
                ar.removeAllViews()
                for (pkg in pk) {
                    val img = ImageView(this@OverlayService)
                    try { img.setImageDrawable(packageManager.getApplicationIcon(pkg)) } catch (e: Exception) { continue }
                    img.setPadding(dp(4), dp(4), dp(4), dp(4))
                    img.setOnClickListener { launchPackage(pkg) }
                    ar.addView(img, LinearLayout.LayoutParams(dp(42), dp(42)))
                }
            }
            h.postDelayed(this, 1500)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        val b = bar
        if (b != null) { try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(b) } catch (e: Exception) { /* gone */ } }
        bar = null
        super.onDestroy()
    }
}
