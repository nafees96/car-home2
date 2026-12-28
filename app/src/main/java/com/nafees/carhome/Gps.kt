package com.nafees.carhome

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject

/** Live trip numbers. Kept in memory and saved when a screen is left, so they survive the app being closed. */
object Trip {
    @Volatile var speedKmh = 0f
    @Volatile var maxKmh = 0f
    @Volatile var distM = 0f
    @Volatile var movingMs = 0L
    @Volatile var lastFixMs = 0L
    @Volatile var hasFix = false
    @Volatile var lat = 0.0
    @Volatile var lon = 0.0
    @Volatile var bearing = 0f
    @Volatile var altitude = 0.0
    private var last: Location? = null
    private var restored = false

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
        lat = l.latitude; lon = l.longitude; altitude = l.altitude
        if (l.hasBearing() && speedKmh > 3f) bearing = l.bearing
        lastFixMs = System.currentTimeMillis()
        hasFix = true
    }

    /** Speed to show: the car's own reading when OBD2 is connected, otherwise GPS. */
    fun shownKmh(): Float {
        if (Obd.connected() && Obd.speed >= 0) return Obd.speed.toFloat()
        val fresh = hasFix && System.currentTimeMillis() - lastFixMs < 5000
        return if (fresh) speedKmh else 0f
    }

    fun persist(c: Context) {
        Prefs.get(c).edit().putFloat("trip_d", distM).putFloat("trip_max", maxKmh).putLong("trip_ms", movingMs).apply()
    }

    fun restore(c: Context) {
        if (restored) return
        restored = true
        val p = Prefs.get(c)
        distM = p.getFloat("trip_d", 0f)
        maxKmh = p.getFloat("trip_max", 0f)
        movingMs = p.getLong("trip_ms", 0L)
    }
}

/** GPS is only listened to while one of our screens is open (battery friendly). */
object Gps {
    private var lm: LocationManager? = null
    private var running = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) { Trip.onLocation(location) }
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    fun start(a: Activity) {
        if (running) return
        if (Build.VERSION.SDK_INT >= 23 && a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            val p = Prefs.get(a)
            if (!p.getBoolean("loc_asked", false)) {
                p.edit().putBoolean("loc_asked", true).apply()
                a.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 11)
            }
            return
        }
        try {
            val m = a.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener)
            lm = m
            running = true
        } catch (e: Exception) { running = false }
    }

    fun stop() {
        try { lm?.removeUpdates(listener) } catch (e: Exception) { /* not started */ }
        running = false
    }
}

/** Saved trips and lifetime totals (used by the history, achievements and service reminders). */
object Stats {
    fun lifetimeM(c: Context): Float = Prefs.get(c).getFloat("life_m", 0f) + Trip.distM

    /** Current odometer in km: the number you entered in Settings plus what the app has measured since. */
    fun odometerKm(c: Context): Int {
        val p = Prefs.get(c)
        return (p.getFloat("odo_set_km", 0f) + (lifetimeM(c) - p.getFloat("odo_set_life_m", 0f)) / 1000f).toInt()
    }

    fun setOdometer(c: Context, km: Int) {
        Prefs.get(c).edit().putFloat("odo_set_km", km.toFloat()).putFloat("odo_set_life_m", lifetimeM(c)).apply()
    }

    fun trips(c: Context): JSONArray = try { JSONArray(Prefs.get(c).getString("trips", "[]")) } catch (e: Exception) { JSONArray() }

    /** Saves the current trip (if it is longer than 200 m) and starts a fresh one. Returns true when a trip was saved. */
    fun saveAndReset(c: Context): Boolean {
        var saved = false
        if (Trip.distM >= 200f) {
            val o = JSONObject()
            o.put("t", System.currentTimeMillis())
            o.put("d", Trip.distM.toDouble())
            o.put("max", Trip.maxKmh.toDouble())
            o.put("ms", Trip.movingMs)
            val out = JSONArray()
            out.put(o)
            val old = trips(c)
            for (i in 0 until minOf(old.length(), 199)) out.put(old.get(i))
            val p = Prefs.get(c)
            p.edit()
                .putString("trips", out.toString())
                .putFloat("life_m", p.getFloat("life_m", 0f) + Trip.distM)
                .putFloat("life_max", maxOf(p.getFloat("life_max", 0f), Trip.maxKmh))
                .putInt("life_trips", p.getInt("life_trips", 0) + 1)
                .apply()
            saved = true
        }
        Trip.reset()
        Trip.persist(c)
        return saved
    }
}
