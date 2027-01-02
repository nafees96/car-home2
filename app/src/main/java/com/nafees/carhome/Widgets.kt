package com.nafees.carhome

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.SweepGradient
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

/** Round gauge in three looks: arc, digital (just the number) and ring. Glows in the accent colour, turns red over the speed alert. */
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
    var warnAt = 0f        // show in red above this value (0 = never)
    private var shown = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = min(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val stroke = max1(s * 0.07f)
        val r = s / 2f - stroke * 1.6f
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        shown += (value - shown) * 0.22f
        if (abs(value - shown) > 0.3f) postInvalidateOnAnimation() else shown = value
        val frac = (shown / max).coerceIn(0f, 1f)
        val warn = warnAt > 0f && value > warnAt
        if (style == 3) { drawAnalog(c, cx, cy, s, frac, warn); return }
        val col = if (warn) 0xFFFF4D4D.toInt() else arcColor
        if (style != 1) {
            val start = if (style == 2) -90f else 135f
            val sweep = if (style == 2) 360f else 270f
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = stroke
            p.shader = null
            p.color = trackColor
            c.drawArc(rect, start, sweep, false, p)
            if (style == 0) {   // fine tick marks outside the arc
                p.strokeCap = Paint.Cap.BUTT
                p.strokeWidth = max(1f, s * 0.008f)
                p.color = subColor and 0x00FFFFFF or 0x66000000
                for (i in 0..20) {
                    val ang = Math.toRadians((start + sweep * i / 20f).toDouble())
                    val len = if (i % 5 == 0) stroke * 0.9f else stroke * 0.45f
                    val r1 = r + stroke * 0.8f
                    c.drawLine(cx + (r1 * Math.cos(ang)).toFloat(), cy + (r1 * Math.sin(ang)).toFloat(),
                        cx + ((r1 + len) * Math.cos(ang)).toFloat(), cy + ((r1 + len) * Math.sin(ang)).toFloat(), p)
                }
                p.strokeCap = Paint.Cap.ROUND
                p.strokeWidth = stroke
            }
            if (frac > 0.005f) {
                // soft glow underneath, then the bright gradient arc
                p.strokeWidth = stroke * 2.1f
                p.color = col and 0x00FFFFFF or 0x30000000
                c.drawArc(rect, start, sweep * frac, false, p)
                p.strokeWidth = stroke
                val dim = (col and 0x00FFFFFF) or 0x66000000
                val sh = SweepGradient(cx, cy, intArrayOf(dim, col, col), floatArrayOf(0f, (sweep / 360f).coerceAtMost(0.99f), 1f))
                val m = Matrix()
                m.postRotate(start, cx, cy)
                sh.setLocalMatrix(m)
                p.shader = sh
                c.drawArc(rect, start, sweep * frac, false, p)
                p.shader = null
            }
        }
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.color = if (warn) col else textColor
        p.typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
        p.textSize = s * (if (style == 1) 0.42f else 0.30f)
        c.drawText(shown.toInt().toString(), cx, cy + s * 0.08f, p)
        p.color = subColor
        p.typeface = Typeface.DEFAULT
        p.letterSpacing = 0.1f
        p.textSize = s * 0.07f
        c.drawText(unit, cx, cy + s * 0.22f, p)
        if (title.isNotEmpty()) {
            p.textSize = s * 0.07f
            c.drawText(title, cx, cy - s * (if (style == 1) 0.28f else 0.22f), p)
        }
        p.letterSpacing = 0f
    }

    private fun drawAnalog(c: Canvas, cx: Float, cy: Float, s: Float, frac: Float, warn: Boolean) {
        val r = s / 2f - s * 0.04f
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.02f
        p.color = trackColor
        c.drawCircle(cx, cy, r, p)
        val steps = 12
        for (i in 0..60) {
            val ang = Math.toRadians(135.0 + 270.0 * i / 60.0)
            val big = i % 5 == 0
            val l = if (big) r * 0.11f else r * 0.05f
            p.strokeWidth = if (big) s * 0.014f else s * 0.006f
            p.color = if (big) textColor else subColor
            c.drawLine(cx + (r * 0.97f * Math.cos(ang)).toFloat(), cy + (r * 0.97f * Math.sin(ang)).toFloat(),
                cx + ((r * 0.97f - l) * Math.cos(ang)).toFloat(), cy + ((r * 0.97f - l) * Math.sin(ang)).toFloat(), p)
        }
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.textSize = s * 0.06f
        p.typeface = Typeface.DEFAULT_BOLD
        p.color = textColor
        for (i in 0..steps step 2) {
            val ang = Math.toRadians(135.0 + 270.0 * i / steps)
            val v = (max * i / steps).toInt()
            c.drawText(v.toString(), cx + (r * 0.70f * Math.cos(ang)).toFloat(), cy + (r * 0.70f * Math.sin(ang)).toFloat() + s * 0.02f, p)
        }
        p.typeface = Typeface.DEFAULT
        p.color = subColor
        p.textSize = s * 0.06f
        c.drawText(unit, cx, cy + r * 0.38f, p)
        p.color = if (warn) 0xFFFF4D4D.toInt() else textColor
        p.textSize = s * 0.13f
        p.typeface = Typeface.DEFAULT_BOLD
        c.drawText(shown.toInt().toString(), cx, cy + r * 0.62f, p)
        val ang = Math.toRadians(135.0 + 270.0 * frac)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = s * 0.022f
        p.color = if (warn) 0xFFFF4D4D.toInt() else arcColor
        c.drawLine(cx, cy, cx + (r * 0.84f * Math.cos(ang)).toFloat(), cy + (r * 0.84f * Math.sin(ang)).toFloat(), p)
        p.style = Paint.Style.FILL
        c.drawCircle(cx, cy, s * 0.035f, p)
        p.typeface = Typeface.DEFAULT
    }

    private fun max1(v: Float): Float = if (v < 4f) 4f else v
    private fun max(a: Float, b: Float): Float = if (a > b) a else b
}

/** A compass needle that follows the direction of travel. */
class CompassView(ctx: Context) : View(ctx) {
    var heading = 0f
    var ringColor = 0
    var needleColor = 0
    var textColor = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val r = s / 2f - s * 0.06f
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.025f
        p.color = ringColor
        c.drawCircle(cx, cy, r, p)
        c.save()
        c.rotate(-heading, cx, cy)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.textSize = s * 0.11f
        p.color = textColor
        p.typeface = Typeface.DEFAULT_BOLD
        c.drawText("N", cx, cy - r + s * 0.14f, p)
        c.drawText("S", cx, cy + r - s * 0.05f, p)
        c.drawText("E", cx + r - s * 0.08f, cy + s * 0.04f, p)
        c.drawText("W", cx - r + s * 0.08f, cy + s * 0.04f, p)
        val path = Path()
        path.moveTo(cx, cy - r * 0.62f)
        path.lineTo(cx - s * 0.05f, cy)
        path.lineTo(cx + s * 0.05f, cy)
        path.close()
        p.color = needleColor
        c.drawPath(path, p)
        c.restore()
        p.color = textColor
        p.textSize = s * 0.15f
        c.drawText(heading.toInt().toString() + "\u00B0", cx, cy + s * 0.10f, p)
    }
}

/** Animated bars that dance while music plays. */
class EqView(ctx: Context) : View(ctx) {
    var playing = false
    var barColor = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hs = FloatArray(18) { 0.1f }
    private val rnd = java.util.Random()

    override fun onDraw(c: Canvas) {
        val n = hs.size
        val gap = width / (n * 4f)
        val bw = (width - gap * (n + 1)) / n
        p.color = barColor
        for (i in 0 until n) {
            val target = if (playing) 0.15f + rnd.nextFloat() * 0.85f else 0.06f
            hs[i] += (target - hs[i]) * 0.25f
            val bh = height * hs[i]
            val x = gap + i * (bw + gap)
            c.drawRoundRect(x, height - bh, x + bw, height.toFloat(), bw / 2f, bw / 2f, p)
        }
        if (playing) postInvalidateDelayed(50)
    }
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
        WDef("aa", "Android Auto", listOf(Pair(1, 1), Pair(2, 1))),
        WDef("nav", "Navigate", listOf(Pair(1, 1), Pair(2, 1))),
        WDef("obd", "Car data", listOf(Pair(1, 1), Pair(2, 1))),
        WDef("radio", "Radio (now playing)", listOf(Pair(2, 1), Pair(4, 1), Pair(2, 2))),
        WDef("switches", "Switches (lights, geyser, TV)", listOf(Pair(4, 1), Pair(2, 1), Pair(2, 2))),
        WDef("compass", "Compass & altitude", g),
        WDef("eq", "Music equalizer", listOf(Pair(2, 1), Pair(4, 1), Pair(1, 1))),
        WDef("road", "Lane view (moves with speed)", listOf(Pair(2, 2), Pair(2, 1), Pair(1, 2))),
        WDef("aclock", "Analog clock", g),
        WDef("battery", "Phone battery", g),
        WDef("s25", "Your phone (notifications)", listOf(Pair(2, 1), Pair(2, 2), Pair(1, 1))),
        WDef("controls", "Volume & brightness", listOf(Pair(2, 1), Pair(4, 1), Pair(2, 2))),
        WDef("map", "Map & search", listOf(Pair(1, 1), Pair(2, 1)))
    )

    const val DEFAULT_LAYOUT = "speed:2x2,clock:2x1,music:2x1,rpm:2x2,trip:2x1,engine:2x1,weather:2x1,aa:1x1,nav:1x1,apps:4x1,obd:2x1,map:2x1"

    class Item(var id: String, var w: Int, var h: Int)

    fun def(id: String): WDef? = defs.firstOrNull { it.id == id }

    fun load(c: Context): MutableList<Item> {
        val raw = Prefs.get(c).getString("layout", DEFAULT_LAYOUT) ?: DEFAULT_LAYOUT
        val out = ArrayList<Item>()
        for (part in raw.split(",")) {
            val cut = part.lastIndexOf(":")
            if (cut < 1) continue
            val bits = listOf(part.substring(0, cut), part.substring(cut + 1))
            if (!AW.isAw(bits[0]) && def(bits[0]) == null) continue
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

    /** Reorders widgets so every page is filled without holes: big ones first, small ones fill the gaps. */
    fun tidy(items: List<Item>): MutableList<Item> {
        val sorted = items.sortedByDescending { it.w.coerceIn(1, 4) * it.h.coerceIn(1, 2) }
        val out = ArrayList<Item>()
        for (page in pages(sorted)) {
            for (t in page.sortedWith(compareBy({ it.second }, { it.third }))) out.add(t.first)
        }
        return out
    }

    /** How many empty cells each page has, for the edit screen. */
    fun emptyCells(items: List<Item>): List<Int> =
        pages(items).map { p -> 8 - p.sumOf { it.first.w.coerceIn(1, 4) * it.first.h.coerceIn(1, 2) } }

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
    private fun styleOf(c: Context): Int = when (Prefs.get(c).getString("gauge_style", "arc")) { "digital" -> 1; "ring" -> 2; "analog" -> 3; else -> 0 }

    private fun card(a: BaseActivity, pal: Palette): FrameLayout {
        val f = FrameLayout(a)
        f.background = a.pressable(pal.card, pal.accent and 0x00FFFFFF or 0x55000000, 18)
        f.setPadding(a.dp(8), a.dp(6), a.dp(8), a.dp(6))
        f.pressScale()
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
        if (AW.isAw(id)) return AW.view(a, pal, id)
        val imp = imperial(a)
        return when (id) {
            "speed" -> {
                val gmax = Prefs.get(a).getInt("gauge_max", 240).toFloat()
                val w = gauge(a, pal, "SPEED", if (imp) "mph" else "km/h", gmax) { val k = Trip.shownKmh(); if (imp) k * 0.621371f else k }
                val limit = (Prefs.get(a).getString("speed_alert", "0") ?: "0").toFloatOrNull() ?: 0f
                ((w.view as FrameLayout).getChildAt(0) as GaugeView).warnAt = limit
                w.view.setOnClickListener { a.open(DashboardActivity::class.java) }
                w
            }
            "compass" -> {
                val card = card(a, pal)
                val cv = CompassView(a)
                cv.ringColor = pal.accent
                cv.needleColor = pal.accent
                cv.textColor = pal.text
                card.addView(cv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                WView(card) { cv.heading = Trip.bearing; cv.invalidate() }
            }
            "road" -> {
                val card = card(a, pal)
                val rv = RoadView(a)
                rv.accent = pal.accent
                rv.line = pal.sub
                card.addView(rv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                card.setOnClickListener { a.open(DashboardActivity::class.java) }
                WView(card) {}
            }
            "aclock" -> {
                val card = card(a, pal)
                val cv = AnalogClockView(a)
                cv.ring = pal.sub
                cv.hand = pal.text
                cv.accent = pal.accent
                card.addView(cv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                WView(card) {}
            }
            "s25" -> {
                val card = card(a, pal)
                val tv = a.label("", 15f, pal.text, true)
                tv.gravity = Gravity.CENTER_VERTICAL
                card.addView(tv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                card.setOnClickListener { a.open(S25Activity::class.java) }
                WView(card) {
                    if (Link.connected) {
                        val n = Link.noteList().firstOrNull()
                        tv.text = "Phone  \u25CF  " + (if (Link.battery >= 0) "${Link.battery}%" + (if (Link.charging) " \u26A1" else "") else "") +
                            (if (Link.ringing) "\n\uD83D\uDCDE Incoming call" else if (n != null) "\n" + n.app + ": " + (if (n.title.isNotBlank()) n.title else n.text) else "\nNo new notifications")
                    } else tv.text = "Phone link\n" + Link.status
                }
            }
            "controls" -> {
                val card = card(a, pal)
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.gravity = Gravity.CENTER
                val am = a.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                fun slider(icon: String, max: Int, start: Int, change: (Int) -> Unit): LinearLayout {
                    val r = LinearLayout(a)
                    r.orientation = LinearLayout.HORIZONTAL
                    r.gravity = Gravity.CENTER_VERTICAL
                    r.addView(a.label(icon, 18f, pal.text), LinearLayout.LayoutParams(a.dp(30), LinearLayout.LayoutParams.WRAP_CONTENT))
                    val sb = android.widget.SeekBar(a)
                    sb.max = max
                    sb.progress = start
                    sb.progressTintList = android.content.res.ColorStateList.valueOf(pal.accent)
                    sb.thumbTintList = android.content.res.ColorStateList.valueOf(pal.accent)
                    sb.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) change(p) }
                        override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                        override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
                    })
                    r.addView(sb, LinearLayout.LayoutParams(0, a.dp(36), 1f))
                    return r
                }
                col.addView(slider("\uD83D\uDD0A", am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC), am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)) {
                    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, it, 0)
                })
                col.addView(slider("\u2600", 100, Prefs.get(a).getInt("bright", 100)) {
                    val v = it.coerceAtLeast(5)
                    Prefs.get(a).edit().putInt("bright", v).apply()
                    a.applyBrightness()
                })
                card.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                WView(card) {}
            }
            "map" -> shortcut(a, pal, "\uD83E\uDDED", "Map", "search & route") { a.open(NavActivity::class.java) }
            "battery" -> gauge(a, pal, "PHONE", "%", 100f) { Battery.percent(a).coerceAtLeast(0).toFloat() }
            "eq" -> {
                val card = card(a, pal)
                val ev = EqView(a)
                ev.barColor = pal.accent
                card.addView(ev, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                var was = false
                WView(card) {
                    val pl = NowPlaying.playing(a)
                    ev.playing = pl
                    if (pl != was) { was = pl; ev.invalidate() }
                }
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
                ic.includeFontPadding = false
                tt.includeFontPadding = false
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
                            "\nLoad       " + (if (Obd.load >= 0) "${Obd.load}%" else "--")+
                            (if (Obd.lPer100() >= 0f) "\nUsing      " + String.format("%.1f", Obd.lPer100()) + " L/100" else "")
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
            "aa" -> shortcut(a, pal, "\uD83D\uDCF1", "Android Auto", "Headunit Reloaded") { a.projection() }
            "nav" -> shortcut(a, pal, "\uD83D\uDDFA\uFE0F", "Navigate", "Waze / Maps") { a.navigate() }
            "radio" -> {
                val card = card(a, pal)
                val row = LinearLayout(a)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                val nm = a.label("Radio", 18f, pal.text, true)
                nm.maxLines = 1
                val sb = a.label("Tap to choose a station", 13f, pal.sub)
                sb.maxLines = 1
                col.addView(nm); col.addView(sb)
                col.setOnClickListener { a.open(RadioActivity::class.java) }
                row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                fun step(d: Int) {
                    val all = Radio.stations(a)
                    val f = Radio.favs(a)
                    val l = all.filter { it.name.lowercase() in f }.ifEmpty { all }
                    val i = l.indexOfFirst { it.name == Radio.current?.name }
                    Radio.play(a, l[((if (i < 0) 0 else i) + d + l.size) % l.size])
                }
                fun btn(t: String, f: () -> Unit): TextView {
                    val b = a.label(t, 22f, pal.text, true)
                    b.gravity = Gravity.CENTER
                    b.setOnClickListener { f() }
                    row.addView(b, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
                    return b
                }
                btn("\u2039") { step(-1) }
                val pp = btn("\u25B6") { if (Radio.state == "stopped" || Radio.state == "error") { (Radio.current ?: Radio.stations(a).first()).let { Radio.play(a, it) } } else Radio.stop() }
                btn("\u203A") { step(1) }
                card.addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                WView(card) {
                    val c = Radio.current
                    nm.text = c?.let { (if (it.freq.isNotEmpty()) it.freq + "  " else "") + it.name } ?: "Radio"
                    sb.text = when (Radio.state) { "loading" -> if (Radio.note.isEmpty()) "Connecting\u2026" else Radio.note; "playing" -> "\u25CF Live"; "error" -> "Could not play. Tap \u25B6"; else -> "Tap \u25B6 to listen" }
                    pp.text = if (Radio.state == "stopped" || Radio.state == "error") "\u25B6" else "\u25A0"
                }
            }
            "switches" -> WView(Switches.view(a, pal)) {}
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
        bottom.addView(btn("Tidy up") { items = Widgets.tidy(items); Widgets.save(this, items); render(); toast("Widgets rearranged to fill every page") }, lpw())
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
            val d = Widgets.def(item.id) ?: if (AW.isAw(item.id)) WDef(item.id, AW.nameOf(this, item.id), listOf(Pair(1, 1), Pair(2, 1), Pair(2, 2), Pair(4, 1), Pair(4, 2))) else continue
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
            row.addView(btn("\u2715") { AW.delete(this, items[i].id); items.removeAt(i); Widgets.save(this, items); render() }, LinearLayout.LayoutParams(dp(48), dp(40)))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, dp(3), 0, dp(3))
            list.addView(row, lp)
        }
        val gaps = Widgets.emptyCells(items)
        val gapTxt = gaps.withIndex().filter { it.value > 0 }.joinToString("   ") { "Page ${it.index + 1}: ${it.value} empty" }
        if (gapTxt.isNotEmpty()) list.addView(label("Gaps:  $gapTxt   (tap Tidy up to close them)", 13f, pal.accent, true))
        list.addView(label("Widgets fill each page left to right, top to bottom (4 columns, 2 rows). Swipe the home screen for more pages.", 12f, pal.sub))
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        if (!AW.result(this, requestCode, resultCode, data)) super.onActivityResult(requestCode, resultCode, data)
    }

    private fun addDialog() {
        val names = (Widgets.defs.map { it.name } + "Phone app widgets\u2026").toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Add a widget")
            .setItems(names) { _, which ->
                if (which == Widgets.defs.size) {
                    AW.pick(this) { id, info ->
                        val s = AW.cells(this, info)
                        items.add(Widgets.Item("aw:$id", s.first, s.second))
                        Widgets.save(this, items)
                        render()
                    }
                    return@setItems
                }
                val d = Widgets.defs[which]
                items.add(Widgets.Item(d.id, d.sizes[0].first, d.sizes[0].second))
                Widgets.save(this, items)
                render()
            }
            .show()
    }
}
