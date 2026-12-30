package com.nafees.carhome

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sqrt

/** Map tiles. CARTO now wants an API key, so we use OpenStreetMap and Esri tiles, which work without one. */
object MapStyle {
    private class Zyx(name: String, maxZ: Int, base: String) :
        org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase(name, 0, maxZ, 256, "", arrayOf(base), "\u00A9 Esri, OpenStreetMap contributors") {
        override fun getTileURLString(i: Long): String =
            baseUrl + org.osmdroid.util.MapTileIndex.getZoom(i) + "/" + org.osmdroid.util.MapTileIndex.getY(i) + "/" + org.osmdroid.util.MapTileIndex.getX(i)
    }

    private const val ESRI = "https://server.arcgisonline.com/ArcGIS/rest/services/"

    fun apply(c: Context, map: MapView, dark: Boolean) {
        var style = Prefs.get(c).getString("map_tiles", "auto") ?: "auto"
        if (style == "auto") style = if (dark) "dark" else "osm"
        when (style) {
            "esri" -> map.setTileSource(Zyx("EsriStreet", 19, ESRI + "World_Street_Map/MapServer/tile/"))
            "dark" -> {
                map.setTileSource(Zyx("EsriDark", 16, ESRI + "Canvas/World_Dark_Gray_Base/MapServer/tile/"))
                try {   // street names on top of the dark base
                    val prov = org.osmdroid.tileprovider.MapTileProviderBasic(c, Zyx("EsriDarkLabels", 16, ESRI + "Canvas/World_Dark_Gray_Reference/MapServer/tile/"))
                    val ov = org.osmdroid.views.overlay.TilesOverlay(prov, c)
                    ov.loadingBackgroundColor = android.graphics.Color.TRANSPARENT
                    ov.loadingLineColor = android.graphics.Color.TRANSPARENT
                    map.overlays.add(0, ov)
                } catch (e: Exception) { }
            }
            else -> map.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK)
        }
        map.isTilesScaledToDpi = true
        map.tilesScaleFactor = 1.6f
    }
}

/** The big arrow in the turn banner. */
class ManeuverView(ctx: Context) : View(ctx) {
    var kind = "straight"
    var color = 0xFFFFFFFF.toInt()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun set(k: String) { if (k != kind) { kind = k; invalidate() } }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        p.color = color
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.13f
        fun head(x: Float, y: Float, dx: Float, dy: Float) {
            // arrow head at (x,y) pointing in direction (dx,dy)
            val l = s * 0.2f
            val nx = -dy
            val ny = dx
            path.reset()
            path.moveTo(x - dx * l + nx * l, y - dy * l + ny * l)
            path.lineTo(x, y)
            path.lineTo(x - dx * l - nx * l, y - dy * l - ny * l)
            c.drawPath(path, p)
        }
        when {
            kind == "arrive" -> {
                p.style = Paint.Style.FILL
                c.drawCircle(cx, cy - s * 0.1f, s * 0.26f, p)
                path.reset(); path.moveTo(cx - s * 0.2f, cy + s * 0.04f); path.lineTo(cx, cy + s * 0.4f); path.lineTo(cx + s * 0.2f, cy + s * 0.04f); path.close()
                c.drawPath(path, p)
                p.color = 0x66000000
                c.drawCircle(cx, cy - s * 0.1f, s * 0.1f, p)
            }
            kind == "round" -> {
                c.drawCircle(cx, cy + s * 0.08f, s * 0.24f, p)
                c.drawLine(cx, cy + s * 0.4f, cx, cy + s * 0.32f, p)
                c.drawLine(cx + s * 0.2f, cy - s * 0.1f, cx + s * 0.36f, cy - s * 0.3f, p)
                head(cx + s * 0.36f, cy - s * 0.3f, 0.5f, -0.85f)
            }
            kind == "uturn" -> {
                path.reset(); path.moveTo(cx - s * 0.18f, cy + s * 0.38f); path.lineTo(cx - s * 0.18f, cy - s * 0.1f)
                path.quadTo(cx - s * 0.18f, cy - s * 0.38f, cx + s * 0.08f, cy - s * 0.38f)
                path.quadTo(cx + s * 0.34f, cy - s * 0.38f, cx + s * 0.34f, cy - s * 0.1f); path.lineTo(cx + s * 0.34f, cy + s * 0.12f)
                c.drawPath(path, p)
                head(cx + s * 0.34f, cy + s * 0.14f, 0f, 1f)
            }
            kind.contains("left") || kind.contains("right") -> {
                val d = if (kind.contains("left")) -1f else 1f
                val sharp = kind.contains("sharp")
                val slight = kind.contains("slight")
                path.reset()
                path.moveTo(cx - d * s * 0.1f, cy + s * 0.4f)
                if (slight) {
                    path.lineTo(cx - d * s * 0.1f, cy)
                    path.lineTo(cx + d * s * 0.2f, cy - s * 0.3f)
                    c.drawPath(path, p); head(cx + d * s * 0.2f, cy - s * 0.3f, d * 0.7f, -0.7f)
                } else if (sharp) {
                    path.lineTo(cx - d * s * 0.1f, cy - s * 0.1f)
                    path.lineTo(cx + d * s * 0.2f, cy + s * 0.15f)
                    c.drawPath(path, p); head(cx + d * s * 0.2f, cy + s * 0.15f, d * 0.7f, 0.7f)
                } else {
                    path.lineTo(cx - d * s * 0.1f, cy - s * 0.05f)
                    path.quadTo(cx - d * s * 0.1f, cy - s * 0.25f, cx + d * s * 0.1f, cy - s * 0.25f)
                    path.lineTo(cx + d * s * 0.32f, cy - s * 0.25f)
                    c.drawPath(path, p); head(cx + d * s * 0.34f, cy - s * 0.25f, d, 0f)
                }
            }
            else -> {
                c.drawLine(cx, cy + s * 0.4f, cx, cy - s * 0.3f, p)
                head(cx, cy - s * 0.34f, 0f, -1f)
            }
        }
    }
}

/** Own map with place search (OpenStreetMap / Nominatim) and driving directions (OSRM), laid out like Google Maps and Waze. Needs internet. */
open class NavActivity : BaseActivity(), TextToSpeech.OnInitListener {
    override val showBack = false
    override val showBar = false
    /** Layout knobs so the Android Auto style home can reuse this map in a narrower space. */
    protected open val coolwalk = false
    protected open val barW = 520
    protected open val turnW = 250
    protected open val etaLeft = 94
    private var searchBar: View? = null

    private class Step(val text: String, val road: String, val icon: String, val lat: Double, val lon: Double)
    private class Place(val name: String, val sub: String, val lat: Double, val lon: Double)

    private lateinit var map: MapView
    private lateinit var search: EditText
    private lateinit var results: LinearLayout
    private lateinit var resultsScroll: ScrollView
    private lateinit var turnCard: LinearLayout
    private lateinit var turnIcon: ManeuverView
    private lateinit var turnDist: TextView
    private lateinit var turnRoad: TextView
    private lateinit var etaCard: LinearLayout
    private lateinit var etaTv: TextView
    private lateinit var speedTv: TextView
    private lateinit var puck: View
    private lateinit var zoomCol: LinearLayout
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
    private var casing: Polyline? = null
    private var routeLine: Polyline? = null
    private var destMarker: Marker? = null
    private var dot: Marker? = null
    private var lastReroute = 0L
    private var lastZoomAt = 0L

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale.getDefault()
    }

    private fun glass(): Int = if (pal.dark) 0xF0161B24.toInt() else 0xF2FFFFFF.toInt()

    private fun roundButton(kind: String, size: Int, onClick: () -> Unit): FrameLayout {
        val f = FrameLayout(this)
        f.background = roundBg(glass(), size / 2)
        f.elevation = dp(6).toFloat()
        f.addView(IconView(this, kind, pal.text), FrameLayout.LayoutParams(dp(size), dp(size), Gravity.CENTER))
        f.setOnClickListener { onClick() }
        f.pressScale()
        return f
    }

    private fun puckBitmap(): Bitmap {
        val s = dp(64)
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = pal.accent and 0x00FFFFFF or 0x33000000
        c.drawCircle(s / 2f, s / 2f, s / 2f, p)
        p.color = 0xFFFFFFFF.toInt()
        c.drawCircle(s / 2f, s / 2f, s * 0.3f, p)
        p.color = pal.accent
        val path = Path()
        path.moveTo(s / 2f, s * 0.24f); path.lineTo(s * 0.67f, s * 0.68f); path.lineTo(s / 2f, s * 0.58f); path.lineTo(s * 0.33f, s * 0.68f); path.close()
        c.drawPath(path, p)
        return b
    }

    override fun buildContent(): View {
        val cfg = Configuration.getInstance()
        cfg.userAgentValue = packageName
        cfg.osmdroidBasePath = java.io.File(cacheDir, "osm")
        cfg.osmdroidTileCache = java.io.File(cacheDir, "osm/tiles")
        tts = TextToSpeech(this, this)

        val root = FrameLayout(this)
        map = MapView(this)
        MapStyle.apply(this, map, pal.dark)
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.controller.setZoom(17.0)
        map.setOnTouchListener { _, e ->
            if (e.actionMasked == android.view.MotionEvent.ACTION_MOVE && follow) { follow = false; showPuck(false) }
            false
        }
        root.addView(map, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        if (Trip.hasFix) map.controller.setCenter(GeoPoint(Trip.lat, Trip.lon))

        // our car: sits in the middle while following, like Waze
        val pb = android.widget.ImageView(this)
        pb.setImageBitmap(puckBitmap())
        puck = pb
        root.addView(puck, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))

        // search bar, Google style: rounded, icon inside
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = roundBg(glass(), 26)
        bar.elevation = dp(8).toFloat()
        bar.setPadding(dp(4), 0, dp(8), 0)
        val back = FrameLayout(this)
        back.addView(IconView(this, "back", pal.text), FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
        back.setOnClickListener { finish() }
        if (coolwalk) back.visibility = View.GONE
        bar.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))
        search = EditText(this)
        search.hint = "Search here"
        search.setHintTextColor(pal.sub)
        search.setTextColor(pal.text)
        search.textSize = 18f
        search.setSingleLine(true)
        search.background = null
        search.inputType = InputType.TYPE_CLASS_TEXT
        search.imeOptions = EditorInfo.IME_ACTION_SEARCH
        search.setOnEditorActionListener { _, id, ev ->
            if (id == EditorInfo.IME_ACTION_SEARCH || (ev != null && ev.keyCode == KeyEvent.KEYCODE_ENTER)) { doSearch(); true } else false
        }
        bar.addView(search, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        val go = FrameLayout(this)
        go.addView(IconView(this, "search", pal.accent), FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER))
        go.setOnClickListener { doSearch() }
        bar.addView(go, LinearLayout.LayoutParams(dp(48), dp(48)))
        val blp = FrameLayout.LayoutParams(dp(barW), dp(52), Gravity.TOP or Gravity.START)
        blp.setMargins(dp(12), dp(10), 0, 0)
        root.addView(bar, blp)
        searchBar = bar

        // results dropdown
        resultsScroll = ScrollView(this)
        results = LinearLayout(this)
        results.orientation = LinearLayout.VERTICAL
        resultsScroll.addView(results)
        resultsScroll.visibility = View.GONE
        resultsScroll.background = roundBg(glass(), 16)
        resultsScroll.elevation = dp(8).toFloat()
        val rlp = FrameLayout.LayoutParams(dp(barW), dp(230), Gravity.TOP or Gravity.START)
        rlp.setMargins(dp(12), dp(68), 0, 0)
        root.addView(resultsScroll, rlp)

        // turn card, top right
        turnCard = LinearLayout(this)
        turnCard.orientation = LinearLayout.HORIZONTAL
        turnCard.gravity = Gravity.CENTER_VERTICAL
        turnCard.background = roundBg(pal.accent and 0x00FFFFFF or 0xF0000000.toInt(), 18)
        turnCard.elevation = dp(8).toFloat()
        turnCard.setPadding(dp(12), dp(8), dp(18), dp(8))
        turnCard.visibility = View.GONE
        val onAccent = if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt()
        turnIcon = ManeuverView(this)
        turnIcon.color = onAccent
        turnCard.addView(turnIcon, LinearLayout.LayoutParams(dp(64), dp(64)))
        val tcol = LinearLayout(this)
        tcol.orientation = LinearLayout.VERTICAL
        turnDist = label("", 30f, onAccent, true)
        turnRoad = label("", 15f, onAccent)
        turnRoad.maxLines = 2
        tcol.addView(turnDist)
        tcol.addView(turnRoad)
        turnCard.addView(tcol, LinearLayout.LayoutParams(dp(turnW), LinearLayout.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(10) })
        root.addView(turnCard, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or (if (coolwalk) Gravity.START else Gravity.END)).also { it.setMargins(if (coolwalk) dp(12) else 0, dp(10), if (coolwalk) 0 else dp(12), 0) })

        // speed bubble, bottom left (Waze)
        speedTv = label("0", 26f, pal.text, true)
        speedTv.gravity = Gravity.CENTER
        speedTv.background = roundBg(glass(), 34)
        speedTv.elevation = dp(6).toFloat()
        root.addView(speedTv, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.BOTTOM or Gravity.START).also { it.setMargins(dp(12), 0, 0, dp(72)) })

        // ETA bar, bottom (Google Maps)
        etaCard = LinearLayout(this)
        etaCard.orientation = LinearLayout.HORIZONTAL
        etaCard.gravity = Gravity.CENTER_VERTICAL
        etaCard.background = roundBg(glass(), 26)
        etaCard.elevation = dp(8).toFloat()
        etaCard.setPadding(dp(20), 0, dp(8), 0)
        etaCard.visibility = View.GONE
        etaTv = label("", 18f, pal.text, true)
        etaCard.addView(etaTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val exit = label("Exit", 16f, 0xFFFFFFFF.toInt(), true)
        exit.gravity = Gravity.CENTER
        exit.background = roundBg(0xFFD93A3A.toInt(), 20)
        exit.setOnClickListener { clearRoute() }
        exit.pressScale()
        etaCard.addView(exit, LinearLayout.LayoutParams(dp(80), dp(40)))
        root.addView(etaCard, FrameLayout.LayoutParams(dp(barW), dp(54), Gravity.BOTTOM or Gravity.START).also { it.setMargins(dp(etaLeft), 0, 0, dp(12)) })

        // right-hand buttons
        zoomCol = LinearLayout(this)
        zoomCol.orientation = LinearLayout.VERTICAL
        zoomCol.addView(roundButton("plus", 48) { follow = false; showPuck(false); map.controller.zoomIn() }, LinearLayout.LayoutParams(dp(48), dp(48)).also { it.bottomMargin = dp(8) })
        zoomCol.addView(roundButton("minus", 48) { follow = false; showPuck(false); map.controller.zoomOut() }, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(zoomCol, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL or Gravity.END).also { it.setMargins(0, dp(40), dp(12), 0) })
        root.addView(roundButton("target", 52) { follow = true; showPuck(true); recenter() },
            FrameLayout.LayoutParams(dp(52), dp(52), Gravity.BOTTOM or Gravity.END).also { it.setMargins(0, 0, dp(12), dp(12)) })
        return root
    }

    private fun showPuck(on: Boolean) {
        puck.visibility = if (on) View.VISIBLE else View.GONE
        val d = dot
        if (!on && Trip.hasFix) {
            val m = d ?: Marker(map).also { it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER); it.icon = android.graphics.drawable.BitmapDrawable(resources, puckBitmap()); dot = it; map.overlays.add(it) }
            m.position = GeoPoint(Trip.lat, Trip.lon)
            map.invalidate()
        } else if (on && d != null) { map.overlays.remove(d); dot = null; map.invalidate() }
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
            var url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=8&q=" + URLEncoder.encode(q, "UTF-8")
            if (Trip.hasFix) url += "&viewbox=${Trip.lon - 0.6},${Trip.lat + 0.6},${Trip.lon + 0.6},${Trip.lat - 0.6}"
            val body = http(url)
            val list = ArrayList<Place>()
            try {
                val arr = JSONArray(body ?: "[]")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val full = o.optString("display_name")
                    list.add(Place(full.substringBefore(","), full.substringAfter(",", "").trim(), o.getDouble("lat"), o.getDouble("lon")))
                }
            } catch (e: Exception) { /* no results */ }
            ui.post {
                results.removeAllViews()
                if (body == null) { toast("No internet, or the search service is busy"); return@post }
                if (list.isEmpty()) { toast("Nothing found"); return@post }
                for (p in list) {
                    val row = LinearLayout(this)
                    row.orientation = LinearLayout.VERTICAL
                    row.setPadding(dp(18), dp(9), dp(18), dp(9))
                    row.addView(label(p.name, 17f, pal.text, true).also { it.maxLines = 1 })
                    row.addView(label(p.sub, 12f, pal.sub).also { it.maxLines = 1 })
                    row.setOnClickListener {
                        resultsScroll.visibility = View.GONE
                        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                        imm.hideSoftInputFromWindow(search.windowToken, 0)
                        route(p)
                    }
                    results.addView(row)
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
                        val type = m.optString("type")
                        val mod = m.optString("modifier")
                        val road = s.optString("name")
                        st.add(Step(describe(type, mod, road), road, iconFor(type, mod), loc.getDouble(1), loc.getDouble(0)))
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

    private fun iconFor(type: String, mod: String): String = when {
        type == "arrive" -> "arrive"
        type == "roundabout" || type == "rotary" -> "round"
        mod == "uturn" -> "uturn"
        mod.contains("left") -> mod.replace(" ", "_")
        mod.contains("right") -> mod.replace(" ", "_")
        else -> "straight"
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
                "left", "right", "slight left", "slight right", "sharp left", "sharp right" -> "Turn $mod$on"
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
        val c = Polyline(map)
        c.setPoints(pts)
        c.outlinePaint.color = if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt()
        c.outlinePaint.strokeWidth = 26f
        val r = Polyline(map)
        r.setPoints(pts)
        r.outlinePaint.color = pal.accent
        r.outlinePaint.strokeWidth = 16f
        map.overlays.add(c)
        map.overlays.add(r)
        casing = c
        routeLine = r
        val m = Marker(map)
        m.position = GeoPoint(dest!!.lat, dest!!.lon)
        m.title = dest!!.name
        map.overlays.add(m)
        destMarker = m
        dot?.let { map.overlays.remove(it); dot = null }
        map.invalidate()
        follow = true
        showPuck(true)
        zoomCol.visibility = View.GONE
        searchBar?.visibility = View.GONE
        resultsScroll.visibility = View.GONE
        etaCard.visibility = View.VISIBLE
        recenter()
        updateGuidance()
    }

    private fun clearRoute(keepDest: Boolean = true) {
        casing?.let { map.overlays.remove(it) }
        routeLine?.let { map.overlays.remove(it) }
        destMarker?.let { map.overlays.remove(it) }
        casing = null; routeLine = null; destMarker = null
        steps = emptyList()
        line = emptyList()
        turnCard.visibility = View.GONE
        etaCard.visibility = View.GONE
        zoomCol.visibility = View.VISIBLE
        searchBar?.visibility = View.VISIBLE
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
        while (stepIdx < steps.size - 1 && meters(Trip.lat, Trip.lon, steps[stepIdx].lat, steps[stepIdx].lon) < 25.0) stepIdx++
        val target = if (stepIdx + 1 < steps.size) steps[stepIdx + 1] else steps[stepIdx]
        val d = meters(Trip.lat, Trip.lon, target.lat, target.lon)
        turnIcon.set(target.icon)
        turnDist.text = fmtDist(d)
        turnRoad.text = if (target.icon == "arrive") "You have arrived" else if (target.road.isNotBlank()) target.road else target.text
        turnCard.visibility = View.VISIBLE
        var best = Double.MAX_VALUE
        var nearest = 0
        for (k in line.indices step 2) {
            val dd = meters(Trip.lat, Trip.lon, line[k].latitude, line[k].longitude)
            if (dd < best) { best = dd; nearest = k }
        }
        val now = System.currentTimeMillis()
        if (best > 80.0 && now - lastReroute > 15000L && dest != null) { lastReroute = now; toast("Rerouting\u2026"); route(dest!!) }
        var rem = 0.0
        for (k in nearest until line.size - 1) rem += meters(line[k].latitude, line[k].longitude, line[k + 1].latitude, line[k + 1].longitude)
        val frac = if (totalDist > 0) (rem / totalDist).coerceIn(0.0, 1.0) else 0.0
        val secs = totalDur * frac
        val mins = (secs / 60.0).toInt()
        val arrive = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now + (secs * 1000).toLong()))
        etaTv.text = "${if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"}  \u2022  ${fmtDist(rem)}  \u2022  $arrive"
        if (spoken != stepIdx && d < 200.0) {
            spoken = stepIdx
            if (ttsReady && Prefs.get(this).getString("nav_voice", "on") != "off") tts?.speak("In ${fmtDist(d)}, ${target.text}", TextToSpeech.QUEUE_FLUSH, null, "nav")
        }
    }

    private val loop = object : Runnable {
        override fun run() {
            val kmh = Trip.shownKmh()
            speedTv.text = kmh.toInt().toString()
            if (follow && Trip.hasFix) {
                map.controller.setCenter(GeoPoint(Trip.lat, Trip.lon))
                map.mapOrientation = if (Trip.speedKmh > 4f) -Trip.bearing else map.mapOrientation
                val now = System.currentTimeMillis()
                if (now - lastZoomAt > 4000L) {   // zoom out a little as you go faster, like Waze
                    lastZoomAt = now
                    val z = when { kmh < 20f -> 18.0; kmh < 50f -> 17.2; kmh < 80f -> 16.4; else -> 15.6 }
                    if (kotlin.math.abs(map.zoomLevelDouble - z) > 0.3) map.controller.setZoom(z)
                }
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
