package com.nafees.carhome

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Round gauge in three looks: arc, digital (just the number) and ring. */
class GaugeView(ctx: Context) : View(ctx) {
    var value = 0f
    var max = 240f
    var unit = "km/h"
    var title = ""
    var style = 0          // 0 arc, 1 digital, 2 ring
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
        val stroke = max1(s * 0.07f)
        val r = s / 2f - stroke
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        val frac = (value / max).coerceIn(0f, 1f)
        if (style != 1) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = stroke
            p.strokeCap = Paint.Cap.ROUND
            p.color = trackColor
            val start = if (style == 2) -90f else 135f
            val sweep = if (style == 2) 360f else 270f
            c.drawArc(rect, start, sweep, false, p)
            if (frac > 0.005f) {
                p.color = arcColor
                c.drawArc(rect, start, sweep * frac, false, p)
            }
        }
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.color = textColor
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = s * (if (style == 1) 0.42f else 0.30f)
        c.drawText(value.toInt().toString(), cx, cy + s * 0.08f, p)
        p.color = subColor
        p.typeface = Typeface.DEFAULT
        p.textSize = s * 0.075f
        c.drawText(unit, cx, cy + s * 0.22f, p)
        if (title.isNotEmpty()) {
            p.textSize = s * 0.08f
            c.drawText(title, cx, cy - s * (if (style == 1) 0.28f else 0.22f), p)
        }
    }

    private fun max1(v: Float): Float = if (v < 4f) 4f else v
}

/** Swipeable pages that snap to a whole page. */
class Pager(ctx: Context) : HorizontalScrollView(ctx) {
    private val row = LinearLayout(ctx)
    var onPage: ((Int, Int) -> Unit)? = null
    private var flung = false

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        row.orientation = LinearLayout.HORIZONTAL
        addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    fun setPages(pages: List<View>) {
        row.removeAllViews()
        for (pg in pages) row.addView(pg, LinearLayout.LayoutParams(if (width > 0) width else 800, LinearLayout.LayoutParams.MATCH_PARENT))
        scrollTo(0, 0)
        onPage?.invoke(0, pages.size)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        for (i in 0 until row.childCount) {
            val v = row.getChildAt(i)
            val lp = v.layoutParams
            lp.width = w
            v.layoutParams = lp
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (width > 0) onPage?.invoke((l.toFloat() / width).roundToInt(), row.childCount)
    }

    override fun fling(velocityX: Int) {
        flung = true
        if (width <= 0) return
        val cur = scrollX.toFloat() / width
        val target = when {
            velocityX > 300 -> ceil(cur.toDouble()).toInt()
            velocityX < -300 -> floor(cur.toDouble()).toInt()
            else -> cur.roundToInt()
        }.coerceIn(0, maxOf(0, row.childCount - 1))
        smoothScrollTo(target * width, 0)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) flung = false
        val r = super.onTouchEvent(ev)
        if ((ev.action == MotionEvent.ACTION_UP || ev.action == MotionEvent.ACTION_CANCEL) && width > 0) {
            post {
                if (!flung) {
                    val target = (scrollX.toFloat() / width).roundToInt().coerceIn(0, maxOf(0, row.childCount - 1))
                    smoothScrollTo(target * width, 0)
                }
            }
        }
        return r
    }
}

class WDef(val id: String, val name: String, val sizes: List<Pair<Int, Int>>)

/** A widget on screen: the view, and what to run every half second to refresh it. */
class WView(val view: View, val update: () -> Unit)

object Widgets {
    private val g = listOf(Pair(1, 1), Pair(2, 2))
    val defs = listOf(
        WDef("speed", "Speedometer", g),
        WDef("rpm", "Engine RPM", g),
        WDef("coolant", "Coolant temperature", g),
        WDef("volts", "Battery voltage", g),
        WDef("load", "Engine load", g),
        WDef("throttle", "Throttle", g),
        WDef("fuel", "Fuel level", g),
        WDef("clock", "Clock & date", listOf(Pair(2, 1), Pair(2, 2), Pair(1, 1))),
        WDef("weather", "Weather", listOf(Pair(2, 1), Pair(1, 1), Pair(2, 2))),
        WDef("music", "Music player", listOf(Pair(2, 1), Pair(2, 2), Pair(4, 1))),
        WDef("trip", "Trip", listOf(Pair(2, 1), Pair(1, 1), Pair(2, 2))),
        WDef("engine", "Engine summary", listOf(Pair(2, 1), Pair(2, 2))),
        WDef("apps", "Pinned apps", listOf(Pair(4, 1), Pair(2, 1))),
        WDef("aa", "Android Auto (Headunit)", listOf(Pair(1, 1), Pair(2, 1))),
        WDef("nav", "Navigate", listOf(Pair(1, 1), Pair(2, 1))),
        WDef("obd", "Car data", listOf(Pair(1, 1), Pair(2, 1)))
    )

    const val DEFAULT_LAYOUT = "speed:2x2,clock:2x1,music:2x1,rpm:2x2,trip:2x1,engine:2x1,weather:2x1,aa:1x1,nav:1x1,obd:1x1,apps:4x1"

    class Item(var id: String, var w: Int, var h: Int)

    fun def(id: String): WDef? = defs.firstOrNull { it.id == id }

    fun load(c: Context): MutableList<Item> {
        val raw = Prefs.get(c).getString("layout", DEFAULT_LAYOUT) ?: DEFAULT_LAYOUT
        val out = ArrayList<Item>()
        for (part in raw.split(",")) {
            val bits = part.split(":")
            if (bits.size != 2 || def(bits[0]) == null) continue
            val wh = bits[1].split("x")
            val w = wh.getOrNull(0)?.toIntOrNull() ?: continue
            val h = wh.getOrNull(1)?.toIntOrNull() ?: continue
            out.add(Item(bits[0], w, h))
        }
        return out
    }

    fun save(c: Context, items: List<Item>) {
        Prefs.get(c).edit().putString("layout", items.joinToString(",") { "${it.id}:${it.w}x${it.h}" }).apply()
    }

    /** Fills pages of 4 columns x 2 rows, first free spot wins. */
    fun pages(items: List<Item>): List<List<Triple<Item, Int, Int>>> {
        val result = ArrayList<MutableList<Triple<Item, Int, Int>>>()
        val occ = ArrayList<Array<BooleanArray>>()
        for (item in items) {
            val w = item.w.coerceIn(1, 4)
            val h = item.h.coerceIn(1, 2)
            var placed = false
            var pg = 0
            while (!placed) {
                if (pg >= occ.size) { occ.add(Array(2) { BooleanArray(4) }); result.add(ArrayList()) }
                loop@ for (r in 0..(2 - h)) {
                    for (cc in 0..(4 - w)) {
                        var free = true
                        for (dr in 0 until h) for (dc in 0 until w) if (occ[pg][r + dr][cc + dc]) free = false
                        if (free) {
                            for (dr in 0 until h) for (dc in 0 until w) occ[pg][r + dr][cc + dc] = true
                            result[pg].add(Triple(item, r, cc))
                            placed = true
                            break@loop
                        }
                    }
                }
                if (!placed) pg++
            }
        }
        return result
    }

    private fun imperial(c: Context) = Prefs.get(c).getString("units", "kmh") == "mph"
    private fun styleOf(c: Context): Int = when (Prefs.get(c).getString("gauge_style", "arc")) { "digital" -> 1; "ring" -> 2; else -> 0 }

    private fun card(a: BaseActivity, pal: Palette): FrameLayout {
        val f = FrameLayout(a)
        f.background = a.pressable(pal.card, pal.accent and 0x00FFFFFF or 0x55000000, 18)
        f.setPadding(a.dp(8), a.dp(6), a.dp(8), a.dp(6))
        return f
    }

    private fun gauge(a: BaseActivity, pal: Palette, title: String, unit: String, max: Float, value: () -> Float): WView {
        val card = card(a, pal)
        val gv = GaugeView(a)
        gv.arcColor = pal.accent
        gv.trackColor = if (pal.dark) 0x33FFFFFF else 0x22000000
        gv.textColor = pal.text
        gv.subColor = pal.sub
        gv.style = styleOf(a)
        gv.title = title
        gv.unit = unit
        gv.max = max
        card.addView(gv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return WView(card) { gv.value = value(); gv.invalidate() }
    }

    fun build(a: BaseActivity, pal: Palette, id: String): WView {
        val imp = imperial(a)
        return when (id) {
            "speed" -> {
                val gmax = Prefs.get(a).getInt("gauge_max", 240).toFloat()
                val w = gauge(a, pal, "SPEED", if (imp) "mph" else "km/h", gmax) { val k = Trip.shownKmh(); if (imp) k * 0.621371f else k }
                w.view.setOnClickListener { a.open(DashboardActivity::class.java) }
                w
            }
            "rpm" -> gauge(a, pal, "RPM", "rpm", 7000f) { if (Obd.connected() && Obd.rpm >= 0) Obd.rpm.toFloat() else 0f }
            "coolant" -> gauge(a, pal, "COOLANT", "\u00B0C", 130f) { if (Obd.connected() && Obd.coolant > -100) Obd.coolant.toFloat() else 0f }
            "volts" -> gauge(a, pal, "BATTERY", "V", 16f) { Obd.volts.removeSuffix("V").trim().toFloatOrNull() ?: 0f }
            "load" -> gauge(a, pal, "LOAD", "%", 100f) { if (Obd.connected() && Obd.load >= 0) Obd.load.toFloat() else 0f }
            "throttle" -> gauge(a, pal, "THROTTLE", "%", 100f) { if (Obd.connected() && Obd.throttle >= 0) Obd.throttle.toFloat() else 0f }
            "fuel" -> gauge(a, pal, "FUEL", "%", 100f) { if (Obd.connected() && Obd.fuel >= 0) Obd.fuel.toFloat() else 0f }
            "clock" -> {
                val card = card(a, pal)
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.gravity = Gravity.CENTER
                val tc = TextClock(a)
                tc.format24Hour = "HH:mm"; tc.format12Hour = "HH:mm"
                tc.textSize = 48f
                tc.setTextColor(pal.text)
                tc.typeface = Typeface.DEFAULT_BOLD
                tc.gravity = Gravity.CENTER
                val dc = TextClock(a)
                dc.format24Hour = "EEEE, d MMMM"; dc.format12Hour = "EEEE, d MMMM"
                dc.textSize = 15f
                dc.setTextColor(pal.sub)
                dc.gravity = Gravity.CENTER
                col.addView(tc)
                col.addView(dc)
                card.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                WView(card) {}
            }
            "weather" -> {
                val card = card(a, pal)
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.gravity = Gravity.CENTER
                val ic = a.label("", 34f, pal.text)
                val tt = a.label("", 18f, pal.text, true)
                ic.gravity = Gravity.CENTER
                tt.gravity = Gravity.CENTER
                col.addView(ic)
                col.addView(tt)
                card.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                card.setOnClickListener { a.open(WeatherActivity::class.java) }
                WView(card) { ic.text = Weather.summaryIcon(a); tt.text = Weather.summary(a) }
            }
            "music" -> {
                val card = card(a, pal)
                val row = LinearLayout(a)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                val art = ImageView(a)
                art.scaleType = ImageView.ScaleType.CENTER_CROP
                art.background = a.roundBg(if (pal.dark) 0x33FFFFFF else 0x22000000, 12)
                row.addView(art, LinearLayout.LayoutParams(a.dp(86), a.dp(86)))
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.setPadding(a.dp(10), 0, 0, 0)
                val tt = a.label("Not playing", 17f, pal.text, true)
                tt.maxLines = 2
                val ar = a.label("", 13f, pal.sub)
                ar.maxLines = 1
                val ctl = LinearLayout(a)
                ctl.orientation = LinearLayout.HORIZONTAL
                val pp = a.label("\u25B6", 26f, pal.text, true)
                fun cb(t: String, size: Float, code: Int): TextView {
                    val b = a.label(t, size, pal.text, true)
                    b.setPadding(a.dp(8), a.dp(2), a.dp(14), a.dp(2))
                    b.setOnClickListener { a.mediaKey(code) }
                    return b
                }
                ctl.addView(cb("\u23EE", 24f, android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS))
                pp.setPadding(a.dp(8), a.dp(2), a.dp(14), a.dp(2))
                pp.setOnClickListener { a.mediaKey(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
                ctl.addView(pp)
                ctl.addView(cb("\u23ED", 24f, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
                col.addView(tt)
                col.addView(ar)
                col.addView(ctl)
                row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                card.addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                var lastArt: android.graphics.Bitmap? = null
                WView(card) {
                    val t = NowPlaying.title(a)
                    tt.text = t ?: "Not playing"
                    ar.text = if (t != null) (NowPlaying.artist(a) ?: "") else "Tap for the player"
                    pp.text = if (NowPlaying.playing(a)) "\u23F8" else "\u25B6"
                    val b = NowPlaying.art(a)
                    if (b !== lastArt) { lastArt = b; if (b != null) art.setImageBitmap(b) else art.setImageDrawable(null) }
                }
            }
            "trip" -> {
                val card = card(a, pal)
                val tv = a.label("", 17f, pal.text, true)
                tv.gravity = Gravity.CENTER
                card.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                card.setOnClickListener { a.open(TripsActivity::class.java) }
                WView(card) {
                    val dist = if (imp) Trip.distM / 1609.34f else Trip.distM / 1000f
                    val unit = if (imp) "mi" else "km"
                    val k = if (imp) 0.621371f else 1f
                    val mins = Trip.movingMs / 60000L
                    tv.text = String.format("TRIP\n%.1f %s\nmax %d  \u2022  %d:%02d h", dist, unit, (Trip.maxKmh * k).toInt(), mins / 60, mins % 60)
                }
            }
            "engine" -> {
                val card = card(a, pal)
                val tv = a.label("", 16f, pal.text)
                tv.gravity = Gravity.CENTER_VERTICAL
                card.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                card.setOnClickListener { a.open(ObdActivity::class.java) }
                WView(card) {
                    tv.text = if (Obd.connected()) {
                        "Coolant   " + (if (Obd.coolant > -100) "${Obd.coolant}\u00B0C" else "--") +
                            "\nBattery   " + (if (Obd.volts.isNotEmpty()) Obd.volts else "--") +
                            "\nLoad       " + (if (Obd.load >= 0) "${Obd.load}%" else "--")
                    } else "ENGINE\nNot connected\n(tap to connect)"
                }
            }
            "apps" -> {
                val card = card(a, pal)
                val row = LinearLayout(a)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER
                val pm = a.packageManager
                val pins = Pins.list(a).filter { a.isInstalled(it) }.take(7)
                if (pins.isEmpty()) row.addView(a.label("Hold an app in Apps to pin it here", 14f, pal.sub))
                for (pkg in pins) {
                    val col = LinearLayout(a)
                    col.orientation = LinearLayout.VERTICAL
                    col.gravity = Gravity.CENTER
                    val img = ImageView(a)
                    try { img.setImageDrawable(pm.getApplicationIcon(pkg)) } catch (e: Exception) { /* no icon */ }
                    col.addView(img, LinearLayout.LayoutParams(a.dp(54), a.dp(54)))
                    val nm = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
                    val t = a.label(nm, 11f, pal.sub)
                    t.maxLines = 1
                    t.gravity = Gravity.CENTER
                    col.addView(t)
                    col.setOnClickListener { a.launchPackage(pkg) }
                    row.addView(col, LinearLayout.LayoutParams(a.dp(86), LinearLayout.LayoutParams.WRAP_CONTENT))
                }
                card.addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                WView(card) {}
            }
            "aa" -> shortcut(a, pal, "\uD83D\uDCF1", "Android Auto", "from your S25") {
                if (!a.launchPackage("gb.xxy.hr")) a.toast("Install Headunit Reloaded to use Android Auto from your S25")
            }
            "nav" -> shortcut(a, pal, "\uD83D\uDDFA\uFE0F", "Navigate", "Waze / Maps") { a.navigate() }
            "obd" -> shortcut(a, pal, "\uD83D\uDD27", "Car data", "OBD2") { a.open(ObdActivity::class.java) }
            else -> WView(card(a, pal)) {}
        }
    }

    private fun shortcut(a: BaseActivity, pal: Palette, icon: String, title: String, sub: String, onClick: () -> Unit): WView {
        val t = a.tile(pal, icon, title, sub, onClick)
        return WView(t) {}
    }
}

class WidgetEditActivity : BaseActivity() {
    override val screenTitle = "Customize home screen"
    private lateinit var items: MutableList<Widgets.Item>
    private lateinit var list: LinearLayout

    override fun buildContent(): View {
        items = Widgets.load(this)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(10), dp(2), dp(10), dp(6))
        val sv = ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        sv.addView(list)
        root.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.addView(btn("+ Add widget") { addDialog() }, lpw())
        bottom.addView(btn("Reset to default") { Prefs.get(this).edit().remove("layout").apply(); items = Widgets.load(this); render() }, lpw())
        root.addView(bottom, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)))
        render()
        return root
    }

    private fun lpw(): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        lp.setMargins(dp(4), dp(3), dp(4), dp(3))
        return lp
    }

    private fun btn(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 16f, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 12)
        b.setPadding(dp(14), dp(6), dp(14), dp(6))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun render() {
        list.removeAllViews()
        for ((i, item) in items.withIndex()) {
            val d = Widgets.def(item.id) ?: continue
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = roundBg(pal.card, 12)
            row.setPadding(dp(12), dp(4), dp(8), dp(4))
            val name = label("${i + 1}.  ${d.name}", 16f, pal.text, true)
            row.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(btn("${item.w} \u00D7 ${item.h}") {
                val idx = d.sizes.indexOfFirst { s -> s.first == item.w && s.second == item.h }
                val n = d.sizes[(idx + 1) % d.sizes.size]
                item.w = n.first; item.h = n.second
                Widgets.save(this, items); render()
            }, LinearLayout.LayoutParams(dp(84), dp(40)))
            row.addView(btn("\u25B2") { if (i > 0) { items.add(i - 1, items.removeAt(i)); Widgets.save(this, items); render() } }, LinearLayout.LayoutParams(dp(48), dp(40)))
            row.addView(btn("\u25BC") { if (i < items.size - 1) { items.add(i + 1, items.removeAt(i)); Widgets.save(this, items); render() } }, LinearLayout.LayoutParams(dp(48), dp(40)))
            row.addView(btn("\u2715") { items.removeAt(i); Widgets.save(this, items); render() }, LinearLayout.LayoutParams(dp(48), dp(40)))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, dp(3), 0, dp(3))
            list.addView(row, lp)
        }
        list.addView(label("Widgets fill each page left to right, top to bottom (4 columns, 2 rows). Swipe the home screen for more pages.", 12f, pal.sub))
    }

    private fun addDialog() {
        val names = Widgets.defs.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Add a widget")
            .setItems(names) { _, which ->
                val d = Widgets.defs[which]
                items.add(Widgets.Item(d.id, d.sizes[0].first, d.sizes[0].second))
                Widgets.save(this, items)
                render()
            }
            .show()
    }
}
