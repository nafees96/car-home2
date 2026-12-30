package com.nafees.carhome

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class DashboardActivity : BaseActivity() {
    override val screenTitle = "Dashboard"
    private lateinit var speed: GaugeView
    private lateinit var rpm: GaugeView
    private lateinit var info: TextView

    private fun imperial(): Boolean = Prefs.get(this).getString("units", "kmh") == "mph"

    private fun gauge(title: String, unit: String, max: Float): GaugeView {
        val g = GaugeView(this)
        g.arcColor = pal.accent
        g.trackColor = if (pal.dark) 0x33FFFFFF else 0x22000000
        g.textColor = pal.text
        g.subColor = pal.sub
        g.title = title
        g.unit = unit
        g.max = max
        g.warnAt = if (title == "SPEED") ((Prefs.get(this).getString("speed_alert", "0") ?: "0").toFloatOrNull() ?: 0f) else 0f
        g.style = when (Prefs.get(this).getString("gauge_style", "arc")) { "digital" -> 1; "ring" -> 2; "analog" -> 3; else -> 0 }
        return g
    }

    private fun btn(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 17f, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 14)
        b.setOnClickListener { onClick() }
        return b
    }

    override fun buildContent(): View {
        val imp = imperial()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setPadding(dp(10), dp(4), dp(10), dp(8))
        val gmax = Prefs.get(this).getInt("gauge_max", 240).toFloat()
        speed = gauge("SPEED", if (imp) "mph" else "km/h", gmax)
        rpm = gauge("RPM", "rpm", 7000f)
        val sp = FrameLayout(this)
        sp.background = roundBg(pal.card, 18)
        sp.addView(speed, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val rp = FrameLayout(this)
        rp.background = roundBg(pal.card, 18)
        rp.addView(rpm, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        fun lp(w: Float): LinearLayout.LayoutParams {
            val l = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, w)
            l.setMargins(dp(4), dp(4), dp(4), dp(4))
            return l
        }
        root.addView(sp, lp(1.5f))
        root.addView(rp, lp(1f))
        val right = LinearLayout(this)
        right.orientation = LinearLayout.VERTICAL
        info = label("", 17f, pal.text)
        info.background = roundBg(pal.card, 18)
        info.setPadding(dp(14), dp(10), dp(14), dp(10))
        info.gravity = Gravity.CENTER_VERTICAL
        right.addView(info, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val b = btn("Save & reset trip") {
            val saved = Stats.saveAndReset(this)
            toast(if (saved) "Trip saved to history" else "Trip reset (too short to save)")
        }
        val blp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52))
        blp.topMargin = dp(8)
        right.addView(b, blp)
        root.addView(right, lp(1.1f))
        return root
    }

    private val tick = object : Runnable {
        override fun run() {
            val imp = imperial()
            val k = if (imp) 0.621371f else 1f
            speed.value = Trip.shownKmh() * k
            speed.invalidate()
            rpm.value = if (Obd.connected() && Obd.rpm >= 0) Obd.rpm.toFloat() else 0f
            rpm.invalidate()
            val unit = if (imp) "mi" else "km"
            val dist = Trip.distM / (if (imp) 1609.34f else 1000f)
            val mins = Trip.movingMs / 60000L
            val hours = Trip.movingMs / 3600000f
            val avg = if (hours > 0.003f) dist / hours else 0f
            val gpsTxt = when {
                Obd.connected() && Obd.speed >= 0 -> "Speed from the car (OBD2)"
                Trip.hasFix && System.currentTimeMillis() - Trip.lastFixMs < 5000 -> "GPS locked"
                else -> "Waiting for GPS\u2026"
            }
            info.text = String.format(
                "Trip   %.1f %s\nTop    %d\nAvg    %d\nTime   %d:%02d h\nOdometer  %d km\n\n%s",
                dist, unit, (Trip.maxKmh * k).toInt(), avg.toInt(), mins / 60, mins % 60, Stats.odometerKm(this@DashboardActivity), gpsTxt
            )
            ui.postDelayed(this, 400)
        }
    }

    override fun onResume() {
        super.onResume()
        ui.post(tick)
    }
}
