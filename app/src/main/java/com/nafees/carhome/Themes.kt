package com.nafees.carhome

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Random

class TP(val id: String, val name: String, val note: String, val bg: Int, val card: Int, val text: Int, val sub: Int, val accent: Int, val dark: Boolean,
         val wall: String = "", val gauge: String = "", val layout: String = "", val radius: String = "")

object Themes {
    private fun t(id: String, name: String, note: String, bg: Long, card: Long, text: Long, sub: Long, accent: Long, dark: Boolean,
                  wall: String = "", gauge: String = "", layout: String = "", radius: String = "") =
        TP(id, name, note, bg.toInt(), card.toInt(), text.toInt(), sub.toInt(), accent.toInt(), dark, wall, gauge, layout, radius)

    private const val L_DRIVE = "speed:2x2,road:2x2,clock:2x1,music:2x1,eq:4x1,aa:1x1,nav:1x1,obd:1x1,apps:4x1"
    private const val L_SPORT = "speed:2x2,rpm:2x2,engine:2x1,trip:2x1,coolant:1x1,volts:1x1,throttle:1x1,load:1x1,music:4x1,aa:1x1,nav:1x1"
    private const val L_TRIP = "weather:2x1,clock:2x1,speed:2x2,music:2x2,nav:1x1,aa:1x1,trip:2x1,apps:4x1"
    private const val L_CALM = "aclock:2x2,music:2x2,weather:2x1,battery:1x1,speed:1x1,nav:1x1,aa:1x1,obd:1x1,apps:4x1"
    private const val L_ECO = "speed:2x2,trip:2x1,engine:2x1,fuel:1x1,coolant:1x1,battery:1x1,volts:1x1,music:2x1,nav:1x1,aa:1x1"
    private const val L_MIN = "speed:2x2,music:2x2,clock:2x1,nav:1x1,aa:1x1"
    private const val L_COCKPIT = "speed:2x2,rpm:2x2,road:2x2,compass:1x1,coolant:1x1,music:2x1,trip:2x1,aa:1x1,nav:1x1"

    val presets = listOf(
        t("midnight", "Midnight", "Deep blue, aurora", 0xFF0B1020, 0xFF151C33, 0xFFEAF0FF, 0xFF8A97B8, 0xFF5B8CFF, true, "aurora", "arc", "", "normal"),
        t("neon", "Neon", "Pink glow, rounded", 0xFF08060F, 0xFF150F26, 0xFFF4EEFF, 0xFF9A8BC2, 0xFFFF2BD6, true, "aurora", "ring", "", "round"),
        t("synthwave", "Synthwave", "Retro road to the sunset", 0xFF0A0418, 0xFF1A0B33, 0xFFFFE6FF, 0xFFB48ACF, 0xFFFF3D9A, true, "road", "ring", L_DRIVE, "normal"),
        t("sunset", "Sunset", "Warm orange waves", 0xFF1A0E14, 0xFF2A1620, 0xFFFFEDE6, 0xFFC79A94, 0xFFFF7A45, true, "waves", "arc", "", "round"),
        t("forest", "Forest", "Calm green aurora", 0xFF0A1410, 0xFF12231B, 0xFFE6F5EC, 0xFF8DB09C, 0xFF3DDC84, true, "aurora", "ring", "", "normal"),
        t("ocean", "Ocean", "Cool cyan waves", 0xFF06161C, 0xFF0E2A33, 0xFFE3F6FB, 0xFF86B4C2, 0xFF22D3EE, true, "waves", "ring", "", "round"),
        t("carbon", "Carbon", "Racing red, analog dials", 0xFF0D0D0D, 0xFF1A1A1A, 0xFFFFFFFF, 0xFF9A9A9A, 0xFFE10600, true, "", "analog", L_SPORT, "sharp"),
        t("gold", "Gold", "Black and gold stars", 0xFF0F0D08, 0xFF1C1810, 0xFFFFF6DC, 0xFFB7A97F, 0xFFF5C518, true, "stars", "analog", "", "normal"),
        t("cockpit", "Cockpit", "Dials, lane view, compass", 0xFF080B10, 0xFF111821, 0xFFE9F1FA, 0xFF7C8DA0, 0xFF00E5FF, true, "stars", "analog", L_COCKPIT, "sharp"),
        t("minimal", "Minimal", "Just speed and music", 0xFF000000, 0xFF0C0C0C, 0xFFFFFFFF, 0xFF7A7A7A, 0xFFFFFFFF, true, "", "digital", L_MIN, "round"),
        t("mint", "Mint", "Light and fresh", 0xFFF2FBF7, 0xFFFFFFFF, 0xFF10302A, 0xFF5C8077, 0xFF12B886, false, "waves", "ring", "", "round"),
        t("paper", "Paper", "Light and warm", 0xFFF6F1E9, 0xFFFFFFFF, 0xFF2B2118, 0xFF7B6A58, 0xFFC2410C, false, "", "arc", "", "normal")
    )

    val scenarios = listOf(
        t("night_drive", "Night drive", "Dim, stars speed up with you", 0xFF050505, 0xFF0F0D0B, 0xFFE8C9A0, 0xFF8A7355, 0xFFFF8A00, true, "stars", "ring", L_DRIVE, "normal"),
        t("sunny_trip", "Sunny road trip", "Bright, big trip widgets", 0xFFFFF4E0, 0xFFFFFFFF, 0xFF3A2A10, 0xFF8A6D3B, 0xFFF59E0B, false, "waves", "arc", L_TRIP, "round"),
        t("rain", "Rainy day", "Rain on the glass", 0xFF0F1519, 0xFF1A252B, 0xFFDDE7EC, 0xFF7F95A0, 0xFF5EA2C4, true, "rain", "ring", L_CALM, "normal"),
        t("sport", "Sport", "Analog dials, black and lime", 0xFF000000, 0xFF141414, 0xFFFFFFFF, 0xFF8C8C8C, 0xFFC6FF00, true, "road", "analog", L_SPORT, "sharp"),
        t("eco", "Eco cruise", "Soft greens, fuel and battery", 0xFFE9F7EC, 0xFFFFFFFF, 0xFF123222, 0xFF5E8A70, 0xFF2E9E5B, false, "aurora", "ring", L_ECO, "round"),
        t("commute", "Commute", "Clean, clock and weather first", 0xFF12161C, 0xFF1D232C, 0xFFEEF2F7, 0xFF8E9AAA, 0xFF4FC3F7, true, "glow", "arc", L_CALM, "normal")
    )

    fun byId(c: Context, id: String): TP? {
        if (id == "custom") return custom(c)
        return (presets + scenarios).firstOrNull { it.id == id }
    }

    fun custom(c: Context): TP? {
        val raw = Prefs.get(c).getString("custom_theme", null) ?: return null
        val p = raw.split(",")
        if (p.size < 6) return null
        return try {
            TP("custom", if (p.size > 6) p[6] else "Generated", "Made for you",
                p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt(), p[5] == "1")
        } catch (e: Exception) { null }
    }

    /** What fits right now: time of day and the cached weather. */
    fun suggestion(c: Context): TP {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        var code = -1
        var temp = 20.0
        try {
            val cur = Weather.cached(c)?.getJSONObject("current")
            if (cur != null) { code = cur.getInt("weather_code"); temp = cur.getDouble("temperature_2m") }
        } catch (e: Exception) { /* no weather yet */ }
        val id = when {
            hour >= 19 || hour < 6 -> "night_drive"
            code >= 51 -> "rain"
            temp >= 28 && code in 0..2 -> "sunny_trip"
            hour in 6..9 || hour in 16..18 -> "commute"
            else -> "eco"
        }
        return scenarios.first { it.id == id }
    }

    fun generate(c: Context): TP {
        val r = Random()
        val hue = r.nextInt(360).toFloat()
        val dark = r.nextInt(10) < 7
        fun hsv(h: Float, s: Float, v: Float) = Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s, v))
        val accentHue = hue + (if (r.nextBoolean()) 150f else 30f + r.nextInt(40))
        val tp = if (dark) TP("custom", "Generated", "Made for you", hsv(hue, 0.55f, 0.09f), hsv(hue, 0.45f, 0.17f), hsv(hue, 0.05f, 0.97f), hsv(hue, 0.25f, 0.72f), hsv(accentHue, 0.75f, 1f), true)
        else TP("custom", "Generated", "Made for you", hsv(hue, 0.05f, 0.97f), Color.WHITE, hsv(hue, 0.6f, 0.15f), hsv(hue, 0.3f, 0.45f), hsv(accentHue, 0.85f, 0.75f), false)
        Prefs.get(c).edit().putString("wall", LiveWallView.ids[Random().nextInt(LiveWallView.ids.size)]).putString("gauge_style", listOf("arc", "ring", "analog")[Random().nextInt(3)]).putString("custom_theme", "${tp.bg},${tp.card},${tp.text},${tp.sub},${tp.accent},${if (tp.dark) 1 else 0},Generated").apply()
        return tp
    }

    /** Applies the colours and, for theme packs, the wallpaper, dial style, corner shape and widget layout too. */
    fun apply(c: Context, id: String) {
        val e = Prefs.get(c).edit().putString("preset", id).putInt("accent_custom", 0)
        val tp = byId(c, id)
        if (tp != null) {
            if (tp.wall.isNotEmpty()) e.putString("wall", tp.wall)
            else if ((Prefs.get(c).getString("wall", "off") ?: "off") == "off") e.putString("wall", "glow")
            if (tp.gauge.isNotEmpty()) e.putString("gauge_style", tp.gauge)
            if (tp.radius.isNotEmpty()) e.putString("radius", tp.radius)
            if (tp.layout.isNotEmpty()) e.putString("layout", tp.layout)
        }
        e.apply()
    }
}

class ThemesActivity : BaseActivity() {
    override val screenTitle = "Themes"

    private fun swatch(tp: TP, selected: Boolean): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_VERTICAL
        box.setPadding(dp(12), dp(8), dp(12), dp(8))
        val bg = roundBg(tp.bg, 16)
        if (selected) bg.setStroke(dp(3), tp.accent)
        box.background = bg
        val bar = View(this)
        bar.background = roundBg(tp.accent, 4)
        box.addView(bar, LinearLayout.LayoutParams(dp(54), dp(6)))
        val chip = View(this)
        chip.background = roundBg(tp.card, 8)
        val clp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(22))
        clp.topMargin = dp(6)
        box.addView(chip, clp)
        val n = label((if (selected) "\u2713 " else "") + tp.name, 15f, tp.text, true)
        n.setPadding(0, dp(6), 0, 0)
        box.addView(n)
        box.addView(label(tp.note, 11f, tp.sub).also { it.maxLines = 2 })
        box.setOnClickListener {
            Themes.apply(this, tp.id)
            recreate()
        }
        return box
    }

    private fun row(parent: LinearLayout, title: String, items: List<TP>, cur: String) {
        parent.addView(label(title, 16f, pal.sub, true).also { it.setPadding(dp(4), dp(10), 0, dp(4)) })
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        for (tp in items) {
            val lp = LinearLayout.LayoutParams(dp(164), dp(112))
            lp.setMargins(dp(4), dp(2), dp(4), dp(2))
            r.addView(swatch(tp, tp.id == cur), lp)
        }
        hs.addView(r)
        parent.addView(hs)
    }

    private fun btn(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 16f, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 12)
        b.setOnClickListener { onClick() }
        return b
    }

    override fun buildContent(): View {
        val cur = Prefs.get(this).getString("preset", "none") ?: "none"
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(12), 0, dp(12), dp(12))
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        val gen = btn("\u2728 Auto-generate a theme") {
            Themes.generate(this)
            Themes.apply(this, "custom")
            recreate()
        }
        val cust = btn("\uD83C\uDF9B\uFE0F Customize") { open(CustomizeActivity::class.java) }
        val reset = btn("Back to auto day/night") {
            Prefs.get(this).edit().putString("preset", "none").apply()
            recreate()
        }
        top.addView(gen, LinearLayout.LayoutParams(0, dp(48), 1f).also { it.setMargins(dp(4), 0, dp(4), 0) })
        top.addView(cust, LinearLayout.LayoutParams(0, dp(48), 1f).also { it.setMargins(dp(4), 0, dp(4), 0) })
        top.addView(reset, LinearLayout.LayoutParams(0, dp(48), 1f).also { it.setMargins(dp(4), 0, dp(4), 0) })
        col.addView(top)
        val sug = Themes.suggestion(this)
        row(col, "Suggested for right now:  " + sug.name, listOf(sug), cur)
        Themes.custom(this)?.let { row(col, "Your generated theme", listOf(it), cur) }
        row(col, "Scenario themes", Themes.scenarios, cur)
        row(col, "Presets", Themes.presets, cur)
        sv.addView(col)
        return sv
    }
}


/** Fine-tune the current look: accent colour, wallpaper, dials, corners, glass, dimming, animations. */
class CustomizeActivity : BaseActivity() {
    override val screenTitle = "Customize"

    private val swatches = intArrayOf(
        0xFF4FC3F7.toInt(), 0xFF5B8CFF.toInt(), 0xFF7C4DFF.toInt(), 0xFFFF2BD6.toInt(), 0xFFFF3D6B.toInt(), 0xFFFF5252.toInt(),
        0xFFFF8A00.toInt(), 0xFFFFC400.toInt(), 0xFFC6FF00.toInt(), 0xFF3DDC84.toInt(), 0xFF00E5C3.toInt(), 0xFFFFFFFF.toInt()
    )

    private fun option(parent: LinearLayout, title: String, key: String, default: String, values: List<Pair<String, String>>) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(label(title, 17f, pal.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val b = label("", 16f, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 12)
        b.setPadding(dp(16), dp(9), dp(16), dp(9))
        fun refresh() {
            val cur = Prefs.get(this).getString(key, default) ?: default
            b.text = values.firstOrNull { it.first == cur }?.second ?: values[0].second
        }
        refresh()
        b.setOnClickListener {
            val cur = Prefs.get(this).getString(key, default) ?: default
            val idx = values.indexOfFirst { it.first == cur }
            Prefs.get(this).edit().putString(key, values[(idx + 1) % values.size].first).apply()
            recreate()
        }
        row.addView(b, LinearLayout.LayoutParams(dp(250), LinearLayout.LayoutParams.WRAP_CONTENT))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(4), 0, dp(4))
        parent.addView(row, lp)
    }

    override fun buildContent(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(2), dp(20), dp(16))
        col.addView(label("Accent colour", 17f, pal.text))
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val sw = LinearLayout(this)
        sw.orientation = LinearLayout.HORIZONTAL
        val cur = Prefs.get(this).getInt("accent_custom", 0)
        for (cc in swatches) {
            val v = View(this)
            val bg = roundBg(cc, 24)
            if (cc == cur) bg.setStroke(dp(3), pal.text)
            v.background = bg
            v.setOnClickListener {
                Prefs.get(this).edit().putInt("accent_custom", cc).apply()
                recreate()
            }
            v.pressScale()
            sw.addView(v, LinearLayout.LayoutParams(dp(44), dp(44)).also { it.setMargins(dp(4), dp(6), dp(4), dp(6)) })
        }
        val rnd = label("\uD83C\uDFB2", 22f, pal.text)
        rnd.gravity = Gravity.CENTER
        rnd.background = pressable(pal.card, pal.accent, 24)
        rnd.setOnClickListener {
            val h = Random().nextInt(360).toFloat()
            Prefs.get(this).edit().putInt("accent_custom", Color.HSVToColor(floatArrayOf(h, 0.8f, 1f))).apply()
            recreate()
        }
        sw.addView(rnd, LinearLayout.LayoutParams(dp(44), dp(44)).also { it.setMargins(dp(4), dp(6), dp(4), dp(6)) })
        hs.addView(sw)
        col.addView(hs)

        val walls = mutableListOf("off" to "Off", "glow" to "Accent glow", "art" to "Album art", "photo" to "My photo", "map" to "Live map")
        for (i in LiveWallView.ids.indices) walls.add(LiveWallView.ids[i] to "\u2728 " + LiveWallView.names[i])
        option(col, "Wallpaper", "wall", "off", walls)
        option(col, "Animated wallpapers", "anim", "on", listOf("on" to "Animate", "off" to "Still"))
        option(col, "Wallpaper dimming", "dim", "mid", listOf("low" to "Light", "mid" to "Medium", "high" to "Strong"))
        option(col, "Dials", "gauge_style", "arc", listOf("arc" to "Arc", "ring" to "Ring", "digital" to "Digital number", "analog" to "Analog needle"))
        option(col, "Corners", "radius", "normal", listOf("sharp" to "Sharp", "normal" to "Normal", "round" to "Very round"))
        option(col, "Cards", "glass", "auto", listOf("auto" to "Auto", "glass" to "Glass (see-through)", "solid" to "Solid"))
        option(col, "Base theme", "theme", "auto", listOf("auto" to "Auto day/night", "day" to "Always day", "night" to "Always night", "amoled" to "Black"))
        val reset = label("Reset all customizations", 16f, pal.text, true)
        reset.gravity = Gravity.CENTER
        reset.background = pressable(pal.card, pal.accent, 12)
        reset.setPadding(dp(18), dp(12), dp(18), dp(12))
        reset.setOnClickListener {
            Prefs.get(this).edit().remove("accent_custom").remove("wall").remove("anim").remove("dim").remove("gauge_style")
                .remove("radius").remove("glass").remove("theme").putString("preset", "none").apply()
            recreate()
        }
        col.addView(reset, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(10) })
        sv.addView(col)
        return sv
    }
}
