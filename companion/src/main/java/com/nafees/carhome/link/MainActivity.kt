package com.nafees.carhome.link

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Three setup steps on the S25; after that it needs no attention. */
class MainActivity : Activity() {
    private lateinit var status: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun button(parent: LinearLayout, text: String, onClick: () -> Unit) {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        parent.addView(b, lp)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(28), dp(20), dp(20))
        col.gravity = Gravity.TOP
        sv.setBackgroundColor(Color.BLACK)
        val title = TextView(this)
        title.text = "Car Home Link"
        title.textSize = 26f
        title.setTextColor(Color.WHITE)
        col.addView(title)
        val intro = TextView(this)
        intro.text = "Sends this phone's notifications, music and battery to Car Home on the Mate 20 Pro, and lets the car screen control your music and answer calls.\n\nThree one-time steps, then it just works whenever your hotspot is on and the Mate is connected to it."
        intro.setTextColor(0xFFB0B8C4.toInt())
        intro.textSize = 15f
        intro.setPadding(0, dp(8), 0, dp(12))
        col.addView(intro)
        status = TextView(this)
        status.textSize = 16f
        status.setTextColor(Color.WHITE)
        col.addView(status)
        button(col, "1. Allow notification access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        button(col, "2. Allow answering calls from the car screen") {
            if (Build.VERSION.SDK_INT >= 26) requestPermissions(arrayOf("android.permission.ANSWER_PHONE_CALLS"), 1)
        }
        button(col, "3. Don't let the battery saver stop it") {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (e: Exception) { /* not available */ }
        }
        val tip = TextView(this)
        tip.text = "\nTurn on your hotspot, connect the Mate to it, and open Car Home on the Mate. It finds this phone by itself. If it does not, enter this phone's hotspot address (often 192.168.43.1 or 10.x.x.1) in Car Home > Settings."
        tip.setTextColor(0xFF8A94A3.toInt())
        tip.textSize = 13f
        col.addView(tip)
        sv.addView(col)
        setContentView(sv)
    }

    override fun onResume() {
        super.onResume()
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        val on = flat.contains(packageName)
        val call = Build.VERSION.SDK_INT < 26 || checkSelfPermission("android.permission.ANSWER_PHONE_CALLS") == PackageManager.PERMISSION_GRANTED
        status.text = (if (on) "\u2705 Notification access is on\n" else "\u274C Notification access is off\n") +
            (if (call) "\u2705 Can answer calls" else "\u274C Cannot answer calls yet")
    }
}
