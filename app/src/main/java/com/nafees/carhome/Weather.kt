package com.nafees.carhome

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Weather from Open-Meteo (free, no account). The last answer is kept so it still shows without internet. */
object Weather {
    private const val DEFAULT_LAT = -34.0
    private const val DEFAULT_LON = 18.6

    fun icon(code: Int): String = when (code) {
        0 -> "\u2600\uFE0F"
        1, 2 -> "\uD83C\uDF24\uFE0F"
        3 -> "\u2601\uFE0F"
        45, 48 -> "\uD83C\uDF2B\uFE0F"
        in 51..57 -> "\uD83C\uDF26\uFE0F"
        in 61..67, in 80..82 -> "\uD83C\uDF27\uFE0F"
        in 71..77, 85, 86 -> "\u2744\uFE0F"
        in 95..99 -> "\u26C8\uFE0F"
        else -> "\uD83C\uDF21\uFE0F"
    }

    fun text(code: Int): String = when (code) {
        0 -> "Clear"
        1, 2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..57 -> "Drizzle"
        in 61..67 -> "Rain"
        in 71..77, 85, 86 -> "Snow"
        in 80..82 -> "Showers"
        in 95..99 -> "Thunderstorm"
        else -> "Unknown"
    }

    fun cached(c: Context): JSONObject? {
        val raw = Prefs.get(c).getString("weather_json", null) ?: return null
        return try { JSONObject(raw) } catch (e: Exception) { null }
    }

    fun updatedAt(c: Context): Long = Prefs.get(c).getLong("weather_time", 0L)

    /** One-line summary for the home screen, e.g. "24\u00B0  Clear". */
    fun summary(c: Context): String {
        val j = cached(c) ?: return "Weather: tap to load"
        return try {
            val cur = j.getJSONObject("current")
            "${Math.round(cur.getDouble("temperature_2m"))}\u00B0  ${text(cur.getInt("weather_code"))}"
        } catch (e: Exception) { "Weather: tap to load" }
    }

    fun summaryIcon(c: Context): String {
        val j = cached(c) ?: return "\u26C5"
        return try { icon(j.getJSONObject("current").getInt("weather_code")) } catch (e: Exception) { "\u26C5" }
    }

    fun location(c: Context): DoubleArray {
        val granted = Build.VERSION.SDK_INT < 23 ||
            c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            try {
                val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                var best: Location? = null
                for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                    val l = try { lm.getLastKnownLocation(p) } catch (e: Exception) { null }
                    if (l != null && (best == null || l.time > best.time)) best = l
                }
                if (best != null) {
                    Prefs.get(c).edit().putFloat("last_lat", best.latitude.toFloat()).putFloat("last_lon", best.longitude.toFloat()).apply()
                    return doubleArrayOf(best.latitude, best.longitude)
                }
            } catch (e: Exception) { /* fall through to the saved position */ }
        }
        val p = Prefs.get(c)
        if (p.contains("last_lat")) return doubleArrayOf(p.getFloat("last_lat", 0f).toDouble(), p.getFloat("last_lon", 0f).toDouble())
        return doubleArrayOf(DEFAULT_LAT, DEFAULT_LON)
    }

    /** Runs on a background thread; callback runs there too (post to the UI yourself). */
    fun fetch(c: Context, cb: (Boolean) -> Unit) {
        val app = c.applicationContext
        Thread {
            var ok = false
            try {
                val loc = location(app)
                val url = "https://api.open-meteo.com/v1/forecast?latitude=${loc[0]}&longitude=${loc[1]}" +
                    "&current=temperature_2m,weather_code,wind_speed_10m" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=4"
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                JSONObject(body).getJSONObject("current")   // sanity check before saving
                Prefs.get(app).edit().putString("weather_json", body).putLong("weather_time", System.currentTimeMillis()).apply()
                ok = true
            } catch (e: Exception) { ok = false }
            cb(ok)
        }.start()
    }
}

class WeatherActivity : BaseActivity() {
    override val screenTitle = "Weather"
    private lateinit var content: LinearLayout
    private lateinit var status: TextView

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(12), dp(4), dp(12), dp(8))
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        root.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        status = label("", 13f, pal.sub)
        root.addView(status)
        return root
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 7)
        }
        render()
        refresh()
    }

    private fun refresh() {
        status.text = "Updating\u2026"
        Weather.fetch(this) { ok ->
            ui.post {
                render()
                if (!ok) status.text = status.text.toString() + "   (no internet, showing the last saved weather)"
            }
        }
    }

    private fun render() {
        content.removeAllViews()
        val j = Weather.cached(this)
        if (j == null) {
            content.addView(label("No weather saved yet. Connect the phone to the internet.", 18f, pal.text))
            status.text = ""
            return
        }
        try {
            val cur = j.getJSONObject("current")
            val code = cur.getInt("weather_code")
            val top = LinearLayout(this)
            top.orientation = LinearLayout.HORIZONTAL
            top.gravity = Gravity.CENTER_VERTICAL
            val ic = label(Weather.icon(code), 64f, pal.text)
            ic.includeFontPadding = false
            ic.gravity = Gravity.CENTER
            top.addView(ic)
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.setPadding(dp(16), 0, 0, 0)
            col.addView(label("${Math.round(cur.getDouble("temperature_2m"))}\u00B0C", 52f, pal.text, true).also { it.includeFontPadding = false })
            col.addView(label("${Weather.text(code)}   \u2022   wind ${Math.round(cur.getDouble("wind_speed_10m"))} km/h", 18f, pal.sub))
            top.addView(col)
            content.addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.2f))

            val daily = j.getJSONObject("daily")
            val days = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val hi = daily.getJSONArray("temperature_2m_max")
            val lo = daily.getJSONArray("temperature_2m_min")
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            val parse = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val show = SimpleDateFormat("EEE", Locale.getDefault())
            for (i in 0 until days.length()) {
                val card = LinearLayout(this)
                card.orientation = LinearLayout.VERTICAL
                card.gravity = Gravity.CENTER
                card.background = roundBg(pal.card, 14)
                val d = parse.parse(days.getString(i))
                val name = if (i == 0) "Today" else if (d != null) show.format(d) else days.getString(i)
                card.addView(label(name, 16f, pal.sub))
                card.addView(label(Weather.icon(codes.getInt(i)), 34f, pal.text).also { it.includeFontPadding = false; it.gravity = Gravity.CENTER })
                card.addView(label("${Math.round(hi.getDouble(i))}\u00B0 / ${Math.round(lo.getDouble(i))}\u00B0", 17f, pal.text, true))
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                row.addView(card, lp)
            }
            content.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            val t = Weather.updatedAt(this)
            status.text = if (t > 0) "Updated " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t)) else ""
        } catch (e: Exception) {
            content.addView(label("The saved weather could not be read. It will refresh when the phone is online.", 16f, pal.text))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }
}
