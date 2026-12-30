package com.nafees.carhome

import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sqrt

/** Own map with place search (OpenStreetMap / Nominatim) and driving directions (OSRM). Needs internet. Experimental. */
class NavActivity : BaseActivity(), TextToSpeech.OnInitListener {
    override val showBack = false
    override val showBar = false

    private class Step(val text: String, val dist: Double, val lat: Double, val lon: Double)
    private class Place(val name: String, val lat: Double, val lon: Double)

    private lateinit var map: MapView
    private lateinit var search: EditText
    private lateinit var results: LinearLayout
    private lateinit var resultsScroll: ScrollView
    private lateinit var banner: TextView
    private lateinit var info: TextView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var steps: List<Step> = emptyList()
    private var line: List<GeoPoint> = emptyList()
    private var stepIdx = 0
    private var spoken = -1
    private var dest: Place? = null
    private var follow = true
    private var totalDist = 0.0
    private var totalDur = 0.0
    private var routeOverlay: Polyline? = null
    private var destMarker: Marker? = null
    private var lastReroute = 0L

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale.getDefault()
    }

    private fun circle(text: String, onClick: () -> Unit): TextView {
        val t = label(text, 20f, pal.text, true)
        t.gravity = Gravity.CENTER
        t.background = roundBg(if (pal.dark) 0xE6141A22.toInt() else 0xE6FFFFFF.toInt(), 24)
        t.setOnClickListener { onClick() }
        t.pressScale()
        return t
    }

    override fun buildContent(): View {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = packageName
        cfg.osmdroidBasePath = java.io.File(cacheDir, "osm")
        cfg.osmdroidTileCache = java.io.File(cacheDir, "osm/tiles")
        tts = TextToSpeech(this, this)

        val root = FrameLayout(this)
        map = MapView(this)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.controller.setZoom(16.5)
        if (pal.dark) map.overlayManager.tilesOverlay.setColorFilter(org.osmdroid.views.overlay.TilesOverlay.INVERT_COLORS)
        map.setOnTouchListener { _, e ->
            if (e.actionMasked == android.view.MotionEvent.ACTION_MOVE) follow = false
            false
        }
        root.addView(map, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        if (Trip.hasFix) map.controller.setCenter(GeoPoint(Trip.lat, Trip.lon))

        // top: back + search box
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(10), dp(8), dp(10), 0)
        top.addView(circle("\u2039") { finish() }, LinearLayout.LayoutParams(dp(46), dp(46)))
        search = EditText(this)
        search.hint = "Where to?"
        search.setHintTextColor(pal.sub)
        search.setTextColor(pal.text)
        search.textSize = 18f
        search.setSingleLine(true)
        search.inputType = InputType.TYPE_CLASS_TEXT
        search.imeOptions = EditorInfo.IME_ACTION_SEARCH
        search.setPadding(dp(16), 0, dp(16), 0)
        search.background = roundBg(if (pal.dark) 0xE6141A22.toInt() else 0xE6FFFFFF.toInt(), 24)
        search.setOnEditorActionListener { _, id, ev ->
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER)) { doSearch(); true } else false
        }
        top.addView(search, LinearLayout.LayoutParams(0, dp(46), 1f).also { it.leftMargin = dp(8) })
        top.addView(circle("\u2315") { doSearch() }, LinearLayout.LayoutParams(dp(46), dp(46)).also { it.leftMargin = dp(8) })
        root.addView(top, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(56)))

        resultsScroll = ScrollView(this)
        results = LinearLayout(this)
        results.orientation = LinearLayout.VERTICAL
        resultsScroll.addView(results)
        resultsScroll.visibility = View.GONE
        resultsScroll.background = roundBg(if (pal.dark) 0xF0141A22.toInt() else 0xF0FFFFFF.toInt(), 14)
        val rlp = FrameLayout.LayoutParams(dp(520), dp(250))
        rlp.setMargins(dp(64), dp(60), 0, 0)
        root.addView(resultsScroll, rlp)

        // turn banner
        banner = label("", 22f, pal.text, true)
        banner.setPadding(dp(18), dp(10), dp(18), dp(10))
        banner.background = roundBg(pal.accent and 0x00FFFFFF or 0xEE000000.toInt(), 16)
        banner.setTextColor(if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt())
        banner.visibility = View.GONE
        val blp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        blp.topMargin = dp(66)
        root.addView(banner, blp)

        // bottom info + buttons
        info = label("", 16f, pal.text, true)
        info.setPadding(dp(16), dp(8), dp(16), dp(8))
        info.background = roundBg(if (pal.dark) 0xE6141A22.toInt() else 0xE6FFFFFF.toInt(), 16)
        info.visibility = View.GONE
        val ilp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START)
        ilp.setMargins(dp(12), 0, 0, dp(12))
        root.addView(info, ilp)
        val side = LinearLayout(this)
        side.orientation = LinearLayout.VERTICAL
        side.addView(circle("+") { map.controller.zoomIn() }, LinearLayout.LayoutParams(dp(46), dp(46)).also { it.bottomMargin = dp(8) })
        side.addView(circle("\u2212") { map.controller.zoomOut() }, LinearLayout.LayoutParams(dp(46), dp(46)).also { it.bottomMargin = dp(8) })
        side.addView(circle("\u25CE") { follow = true; recenter() }, LinearLayout.LayoutParams(dp(46), dp(46)).also { it.bottomMargin = dp(8) })
        side.addView(circle("\u2715") { clearRoute() }, LinearLayout.LayoutParams(dp(46), dp(46)))
        val slp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END)
        slp.setMargins(0, 0, dp(12), dp(12))
        root.addView(side, slp)
        return root
    }

    private fun recenter() {
        if (Trip.hasFix) {
            map.controller.animateTo(GeoPoint(Trip.lat, Trip.lon))
            map.mapOrientation = if (Trip.speedKmh > 4f) -Trip.bearing else 0f
        } else toast("Waiting for GPS\u2026")
    }

    private fun http(url: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 12000
        c.setRequestProperty("User-Agent", "CarHome/1.0 (personal car launcher)")
        c.inputStream.bufferedReader().use { it.readText() }
    } catch (e: Exception) { null }

    private fun doSearch() {
        val q = search.text.toString().trim()
        if (q.isEmpty()) return
        toast("Searching\u2026")
        Thread {
            var url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&q=" + URLEncoder.encode(q, "UTF-8")
            if (Trip.hasFix) {
                // prefer results near the car
                url += "&viewbox=${Trip.lon - 0.6},${Trip.lat + 0.6},${Trip.lon + 0.6},${Trip.lat - 0.6}"
            }
            val body = http(url)
            val list = ArrayList<Place>()
            try {
                val arr = JSONArray(body ?: "[]")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(Place(o.optString("display_name"), o.getDouble("lat"), o.getDouble("lon")))
                }
            } catch (e: Exception) { /* no results */ }
            ui.post {
                results.removeAllViews()
                if (body == null) { toast("No internet, or the search service is busy"); return@post }
                if (list.isEmpty()) { toast("Nothing found"); return@post }
                for (p in list) {
                    val t = label(p.name, 15f, pal.text)
                    t.setPadding(dp(14), dp(10), dp(14), dp(10))
                    t.maxLines = 2
                    t.setOnClickListener { resultsScroll.visibility = View.GONE; route(p) }
                    results.addView(t)
                }
                resultsScroll.visibility = View.VISIBLE
            }
        }.start()
    }

    private fun route(p: Place) {
        if (!Trip.hasFix) { toast("Waiting for GPS before I can route"); return }
        dest = p
        toast("Finding the way\u2026")
        val url = "https://router.project-osrm.org/route/v1/driving/${Trip.lon},${Trip.lat};${p.lon},${p.lat}?overview=full&geometries=geojson&steps=true"
        Thread {
            val body = http(url)
            try {
                val route = JSONObject(body ?: "{}").getJSONArray("routes").getJSONObject(0)
                val coords = route.getJSONObject("geometry").getJSONArray("coordinates")
                val pts = ArrayList<GeoPoint>()
                for (i in 0 until coords.length()) { val c = coords.getJSONArray(i); pts.add(GeoPoint(c.getDouble(1), c.getDouble(0))) }
                val st = ArrayList<Step>()
                val legs = route.getJSONArray("legs")
                for (l in 0 until legs.length()) {
                    val ss = legs.getJSONObject(l).getJSONArray("steps")
                    for (i in 0 until ss.length()) {
                        val s = ss.getJSONObject(i)
                        val m = s.getJSONObject("maneuver")
                        val loc = m.getJSONArray("location")
                        st.add(Step(describe(m.optString("type"), m.optString("modifier"), s.optString("name")), s.optDouble("distance"), loc.getDouble(1), loc.getDouble(0)))
                    }
                }
                val dist = route.optDouble("distance")
                val dur = route.optDouble("duration")
                ui.post { showRoute(pts, st, dist, dur) }
            } catch (e: Exception) {
                ui.post { toast("Could not find a route") }
            }
        }.start()
    }

    private fun describe(type: String, mod: String, road: String): String {
        val on = if (road.isNotBlank()) " onto $road" else ""
        return when (type) {
            "depart" -> "Head out" + (if (road.isNotBlank()) " on $road" else "")
            "arrive" -> "You have arrived"
            "roundabout", "rotary" -> "At the roundabout take the exit$on"
            "continue" -> "Continue$on"
            "merge" -> "Merge$on"
            "fork" -> (if (mod.contains("left")) "Keep left" else "Keep right") + on
            "end of road" -> "At the end of the road turn $mod$on"
            else -> when (mod) {
                "left", "right" -> "Turn $mod$on"
                "slight left", "slight right", "sharp left", "sharp right" -> "Turn $mod$on"
                "uturn" -> "Make a U-turn"
                "straight" -> "Continue straight$on"
                else -> "Continue$on"
            }
        }
    }

    private fun showRoute(pts: List<GeoPoint>, st: List<Step>, dist: Double, dur: Double) {
        clearRoute(false)
        line = pts
        steps = st
        stepIdx = 0
        spoken = -1
        totalDist = dist
        totalDur = dur
        val pl = Polyline(map)
        pl.setPoints(pts)
        pl.outlinePaint.color = pal.accent
        pl.outlinePaint.strokeWidth = 14f
        map.overlays.add(pl)
        routeOverlay = pl
        val m = Marker(map)
        m.position = GeoPoint(dest!!.lat, dest!!.lon)
        m.title = dest!!.name
        map.overlays.add(m)
        destMarker = m
        map.invalidate()
        follow = true
        info.visibility = View.VISIBLE
        recenter()
        updateGuidance()
    }

    private fun clearRoute(keepDest: Boolean = true) {
        routeOverlay?.let { map.overlays.remove(it) }
        destMarker?.let { map.overlays.remove(it) }
        routeOverlay = null
        destMarker = null
        steps = emptyList()
        line = emptyList()
        banner.visibility = View.GONE
        info.visibility = View.GONE
        if (!keepDest) return
        dest = null
        map.invalidate()
    }

    private fun meters(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val dx = (bLon - aLon) * 111320.0 * cos(Math.toRadians((aLat + bLat) / 2))
        val dy = (bLat - aLat) * 110540.0
        return sqrt(dx * dx + dy * dy)
    }

    private fun fmtDist(m: Double): String = if (m >= 1000) String.format("%.1f km", m / 1000) else "${(m / 10).toInt() * 10} m"

    private fun updateGuidance() {
        if (steps.isEmpty() || !Trip.hasFix) return
        // advance to the next manoeuvre once we are close to the current one
        while (stepIdx < steps.size - 1 && meters(Trip.lat, Trip.lon, steps[stepIdx].lat, steps[stepIdx].lon) < 25.0) stepIdx++
        val s = steps[minOf(stepIdx + 0, steps.size - 1)]
        val next = if (stepIdx + 1 < steps.size) steps[stepIdx + 1] else s
        val d = meters(Trip.lat, Trip.lon, next.lat, next.lon)
        val target = if (stepIdx + 1 < steps.size) next else s
        banner.text = "${fmtDist(d)}   ${target.text}"
        banner.visibility = View.VISIBLE
        // off the route? ask for a new one
        var best = Double.MAX_VALUE
        var i = 0
        while (i < line.size) { best = minOf(best, meters(Trip.lat, Trip.lon, line[i].latitude, line[i].longitude)); i += 3 }
        val now = System.currentTimeMillis()
        if (best > 80.0 && now - lastReroute > 15000L && dest != null) { lastReroute = now; toast("Rerouting\u2026"); route(dest!!) }
        // remaining distance along the way (rough): straight lines through the remaining points
        var rem = 0.0
        var nearest = 0
        var bd = Double.MAX_VALUE
        for (k in line.indices) { val dd = meters(Trip.lat, Trip.lon, line[k].latitude, line[k].longitude); if (dd < bd) { bd = dd; nearest = k } }
        for (k in nearest until line.size - 1) rem += meters(line[k].latitude, line[k].longitude, line[k + 1].latitude, line[k + 1].longitude)
        val frac = if (totalDist > 0) (rem / totalDist).coerceIn(0.0, 1.0) else 0.0
        val mins = (totalDur * frac / 60.0).toInt()
        info.text = "${fmtDist(rem)}  \u2022  ${mins / 60}:${"%02d".format(mins % 60)} h  \u2022  ${dest?.name?.substringBefore(",") ?: ""}"
        // speak once per step when about 150 m away, and on arrival
        val speakIdx = if (stepIdx + 1 < steps.size) stepIdx + 1 else stepIdx
        if (spoken != speakIdx && (d < 150.0 || speakIdx == stepIdx)) {
            spoken = speakIdx
            if (ttsReady && Prefs.get(this).getString("nav_voice", "on") != "off") tts?.speak("In ${fmtDist(d)}, ${target.text}", TextToSpeech.QUEUE_FLUSH, null, "nav")
        }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (follow && Trip.hasFix) {
                map.controller.setCenter(GeoPoint(Trip.lat, Trip.lon))
                map.mapOrientation = if (Trip.speedKmh > 4f) -Trip.bearing else map.mapOrientation
            }
            updateGuidance()
            ui.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        map.onResume()
        ui.post(loop)
    }

    override fun onPause() {
        map.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
