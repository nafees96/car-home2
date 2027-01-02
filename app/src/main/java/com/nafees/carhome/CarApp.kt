package com.nafees.carhome

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager

/** Watches the phone's USB/power link to the head unit, so Car Home can shut itself down when the car is switched off. */
class CarApp : com.andrerinas.openheadunit.App() {
    companion object {
        val acts = ArrayList<Activity>()
        var sleeper: Activity? = null
    }

    private val h = Handler(Looper.getMainLooper())

    private val check = Runnable {
        if (!Prefs.get(this).getBoolean("close_off", true)) return@Runnable
        if (acts.isEmpty()) return@Runnable
        val bat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = bat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val usb = registerReceiver(null, IntentFilter("android.hardware.usb.action.USB_STATE"))
        val usbUp = usb?.getBooleanExtra("connected", false) ?: false
        if (plugged == 0 && !usbUp) closeApp()
    }

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> { h.removeCallbacks(check); sleeper?.finish() }
                "android.hardware.usb.action.USB_STATE" -> {
                    if (i.getBooleanExtra("connected", true)) { h.removeCallbacks(check); sleeper?.finish() }
                    else schedule()
                }
                Intent.ACTION_POWER_DISCONNECTED -> schedule()
            }
        }
    }

    private fun schedule() {
        h.removeCallbacks(check)
        h.postDelayed(check, 6000)   // wait a few seconds so a brief glitch does not close the app
    }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        AaAuto.sync(this)
        val f = IntentFilter()
        f.addAction(Intent.ACTION_POWER_CONNECTED)
        f.addAction(Intent.ACTION_POWER_DISCONNECTED)
        f.addAction("android.hardware.usb.action.USB_STATE")
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(rx, f, Context.RECEIVER_EXPORTED) else registerReceiver(rx, f)
        Link.start(this)
    }

    /** Car off: tell the built-in Android Auto to disconnect and stop, so it does not keep trying to reconnect. */
    @Suppress("DEPRECATION")
    private fun stopHeadunit() {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val running = am.getRunningServices(200).any { it.service.className == "com.andrerinas.openheadunit.aap.AapService" }
            if (running) {
                val i = Intent(this, com.andrerinas.openheadunit.aap.AapService::class.java)
                i.action = com.andrerinas.openheadunit.aap.AapService.ACTION_STOP_SERVICE
                startService(i)
            }
        } catch (e: Throwable) { /* nothing to stop */ }
    }

    private fun closeApp() {
        stopHeadunit()
        AudioRelay.stop(this)
        Radio.stop()
        Obd.disconnect()
        Gps.stop()
        OverlayService.suppressed = true
        stopService(Intent(this, OverlayService::class.java))
        // black screen first: it covers Headunit Reloaded and lets the phone's normal screen timeout put it to sleep
        val i = Intent(this, SleepActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try { startActivity(i) } catch (e: Exception) { /* ignore */ }
        for (a in ArrayList(acts)) { try { a.finish() } catch (e: Exception) { /* already gone */ } }
        Running.closeAll(this, true)
        h.postDelayed({
            try {
                val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                am.killBackgroundProcesses("gb.xxy.hr")
            } catch (e: Exception) { /* no permission: harmless */ }
        }, 2500)
    }
}

/** Plain black screen shown after the car is switched off. It does not keep the display awake. */
class SleepActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CarApp.sleeper = this
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val v = View(this)
        v.setBackgroundColor(Color.BLACK)
        v.setOnClickListener {
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
        }
        setContentView(v)
    }

    override fun onDestroy() {
        if (CarApp.sleeper === this) CarApp.sleeper = null
        super.onDestroy()
    }
}
