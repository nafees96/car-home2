package com.nafees.carhome

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

/** Trip numbers live here so they survive leaving and re-entering the dashboard. */
object Trip {
    @Volatile var speedKmh = 0f
    @Volatile var maxKmh = 0f
    @Volatile var distM = 0f
    @Volatile var movingMs = 0L
    @Volatile var lastFixMs = 0L
    @Volatile var hasFix = false
    var last: Location? = null

    fun reset() {
        maxKmh = 0f; distM = 0f; movingMs = 0L; last = null
    }

    fun onLocation(l: Location) {
        val kmh = if (l.hasSpeed()) l.speed * 3.6f else 0f
        speedKmh = if (kmh < 2f) 0f else kmh   // ignore GPS drift while standing still
        if (speedKmh > maxKmh) maxKmh = speedKmh
        val prev = last
        if (prev != null && l.accuracy < 50f && speedKmh > 0f) {
            distM += prev.distanceTo(l)
            movingMs += (l.time - prev.time).coerceIn(0L, 5000L)
        }
        last = l
        lastFixMs = System.currentTimeMillis()
        hasFix = true
    }
}

class GaugeView(ctx: Context) : View(ctx) {
    var value = 0f
    var max = 240f
    var unit = "km/h"
    var arcColor = 0
    var trackColor = 0
    var textColor = 0
    var subColor = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = min(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val r = s / 2f - 26f
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 22f
        p.strokeCap = Paint.Cap.ROUND
        p.color = trackColor
        c.drawArc(rect, 135f, 270f, false, p)
        val frac = (value / max).coerceIn(0f, 1f)
        if (frac > 0.005f) {
            p.color = arcColor
            c.drawArc(rect, 135f, 270f * frac, false, p)
        }
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.color = textColor
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = s * 0.30f
        c.drawText(value.toInt().toString(), cx, cy + s * 0.08f, p)
        p.color = subColor
        p.typeface = Typeface.DEFAULT
        p.textSize = s * 0.07f
        c.drawText(unit, cx, cy + s * 0.20f, p)
    }
}

class DashboardActivity : BaseActivity() {
    override val screenTitle = "Dashboard"
    private lateinit var gauge: GaugeView
    private lateinit var tvMax: TextView
    private lateinit var tvAvg: TextView
    private lateinit var tvTrip: TextView
    private lateinit var tvTime: TextView
    private lateinit var tvRpm: TextView
    private lateinit var tvTemp: TextView
    private lateinit var gps: TextView
    private var lm: LocationManager? = null

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) { Trip.onLocation(location) }
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private fun imperial(): Boolean = Prefs.get(this).getString("units", "kmh") == "mph"
    private fun conv(kmh: Float): Float = if (imperial()) kmh * 0.621371f else kmh

    private fun stat(title: String): Pair<View, TextView> {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.background = roundBg(pal.card, 14)
        box.addView(label(title, 13f, pal.sub))
        val v = label("--", 26f, pal.text, true)
        box.addView(v)
        return Pair(box, v)
    }

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setPadding(dp(10), dp(2), dp(10), dp(10))

        gauge = GaugeView(this)
        gauge.arcColor = pal.accent
        gauge.trackColor = pal.card
        gauge.textColor = pal.text
        gauge.subColor = pal.sub
        gauge.max = Prefs.get(this).getInt("gauge_max", 240).toFloat()
        val glp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.1f)
        root.addView(gauge, glp)

        val right = LinearLayout(this)
        right.orientation = LinearLayout.VERTICAL
        val (b1, v1) = stat("TOP SPEED"); tvMax = v1
        val (b2, v2) = stat("AVERAGE (moving)"); tvAvg = v2
        val (b3, v3) = stat("TRIP DISTANCE"); tvTrip = v3
        val (b4, v4) = stat("MOVING TIME"); tvTime = v4
        val (b5, v5) = stat("ENGINE RPM"); tvRpm = v5
        val (b6, v6) = stat("COOLANT"); tvTemp = v6
        val pairs = listOf(Pair(b1, b2), Pair(b3, b4), Pair(b5, b6))
        for (pr in pairs) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            for (b in listOf(pr.first, pr.second)) {
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                row.addView(b, lp)
            }
            right.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        gps = label("", 13f, pal.sub)
        gps.gravity = Gravity.CENTER_VERTICAL
        bottom.addView(gps, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        val reset = label("Reset trip", 15f, pal.text, true)
        reset.gravity = Gravity.CENTER
        reset.background = pressable(pal.card, pal.accent, 12)
        reset.setPadding(dp(16), 0, dp(16), 0)
        reset.setOnClickListener { Trip.reset(); toast("Trip reset") }
        bottom.addView(reset, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        right.addView(bottom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)))
        root.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.5f))
        return root
    }

    override fun onResume() {
        super.onResume()
        startGps()
        ui.post(refresh)
    }

    override fun onPause() {
        try { lm?.removeUpdates(listener) } catch (e: Exception) { /* not started */ }
        super.onPause()
    }

    private fun startGps() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 11)
            return
        }
        try {
            val m = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm = m
            m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
        } catch (e: Exception) {
            toast("Could not start GPS")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) startGps()
    }

    private val refresh = object : Runnable {
        override fun run() {
            val unit = if (imperial()) "mph" else "km/h"
            val fresh = Trip.hasFix && System.currentTimeMillis() - Trip.lastFixMs < 5000
            gauge.unit = unit
            gauge.value = if (fresh) conv(Trip.speedKmh) else 0f
            gauge.invalidate()
            val dUnit = if (imperial()) "mi" else "km"
            val dist = if (imperial()) Trip.distM / 1609.34f else Trip.distM / 1000f
            tvMax.text = "${conv(Trip.maxKmh).toInt()} $unit"
            val avg = if (Trip.movingMs > 0) conv((Trip.distM / (Trip.movingMs / 1000f)) * 3.6f) else 0f
            tvAvg.text = "${avg.toInt()} $unit"
            tvTrip.text = String.format("%.1f %s", dist, dUnit)
            val mins = Trip.movingMs / 60000L
            tvTime.text = String.format("%d:%02d h", mins / 60, mins % 60)
            tvRpm.text = if (Obd.connected() && Obd.rpm >= 0) "${Obd.rpm} rpm" else "--"
            tvTemp.text = if (Obd.connected() && Obd.coolant > -100) "${Obd.coolant}\u00B0C" else "--"
            gps.text = if (fresh) "GPS: locked" else "GPS: waiting for a signal\u2026"
            ui.postDelayed(this, 500)
        }
    }
}
