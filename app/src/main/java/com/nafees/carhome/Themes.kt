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

class TP(val id: String, val name: String, val note: String, val bg: Int, val card: Int, val text: Int, val sub: Int, val accent: Int, val dark: Boolean)

object Themes {
    private fun t(id: String, name: String, note: String, bg: Long, card: Long, text: Long, sub: Long, accent: Long, dark: Boolean) =
        TP(id, name, note, bg.toInt(), card.toInt(), text.toInt(), sub.toInt(), accent.toInt(), dark)

    val presets = listOf(
        t("midnight", "Midnight", "Deep blue", 0xFF0B1020, 0xFF151C33, 0xFFEAF0FF, 0xFF8A97B8, 0xFF5B8CFF, true),
        t("neon", "Neon", "Purple and pink glow", 0xFF08060F, 0xFF150F26, 0xFFF4EEFF, 0xFF9A8BC2, 0xFFFF2BD6, true),
        t("sunset", "Sunset", "Warm orange dusk", 0xFF1A0E14, 0xFF2A1620, 0xFFFFEDE6, 0xFFC79A94, 0xFFFF7A45, true),
        t("forest", "Forest", "Calm green", 0xFF0A1410, 0xFF12231B, 0xFFE6F5EC, 0xFF8DB09C, 0xFF3DDC84, true),
        t("ocean", "Ocean", "Cool cyan", 0xFF06161C, 0xFF0E2A33, 0xFFE3F6FB, 0xFF86B4C2, 0xFF22D3EE, true),
        t("carbon", "Carbon", "Black with racing red", 0xFF0D0D0D, 0xFF1A1A1A, 0xFFFFFFFF, 0xFF9A9A9A, 0xFFE10600, true),
        t("gold", "Gold", "Black and gold", 0xFF0F0D08, 0xFF1C1810, 0xFFFFF6DC, 0xFFB7A97F, 0xFFF5C518, true),
        t("mint", "Mint", "Light and fresh", 0xFFF2FBF7, 0xFFFFFFFF, 0xFF10302A, 0xFF5C8077, 0xFF12B886, false),
        t("paper", "Paper", "Light and warm", 0xFFF6F1E9, 0xFFFFFFFF, 0xFF2B2118, 0xFF7B6A58, 0xFFC2410C, false)
    )

    val scenarios = listOf(
        t("night_drive", "Night drive", "Dim, warm, low glare", 0xFF050505, 0xFF0F0D0B, 0xFFE8C9A0, 0xFF8A7355, 0xFFFF8A00, true),
        t("sunny_trip", "Sunny road trip", "Bright for daylight", 0xFFFFF4E0, 0xFFFFFFFF, 0xFF3A2A10, 0xFF8A6D3B, 0xFFF59E0B, false),
        t("rain", "Rainy day", "Cool grey-blue", 0xFF0F1519, 0xFF1A252B, 0xFFDDE7EC, 0xFF7F95A0, 0xFF5EA2C4, true),
        t("sport", "Sport", "Pure black, lime", 0xFF000000, 0xFF141414, 0xFFFFFFFF, 0xFF8C8C8C, 0xFFC6FF00, true),
        t("eco", "Eco cruise", "Soft greens", 0xFFE9F7EC, 0xFFFFFFFF, 0xFF123222, 0xFF5E8A70, 0xFF2E9E5B, false),
        t("commute", "Commute", "Clean and neutral", 0xFF12161C, 0xFF1D232C, 0xFFEEF2F7, 0xFF8E9AAA, 0xFF4FC3F7, true)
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
        Prefs.get(c).edit().putString("custom_theme", "${tp.bg},${tp.card},${tp.text},${tp.sub},${tp.accent},${if (tp.dark) 1 else 0},Generated").apply()
        return tp
    }

    fun apply(c: Context, id: String) {
        val e = Prefs.get(c).edit().putString("preset", id)
        if ((Prefs.get(c).getString("wall", "off") ?: "off") == "off") e.putString("wall", "glow")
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
        box.addView(label(tp.note, 11f, tp.sub))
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
            val lp = LinearLayout.LayoutParams(dp(158), dp(104))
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
        val reset = btn("Back to auto day/night") {
            Prefs.get(this).edit().putString("preset", "none").apply()
            recreate()
        }
        top.addView(gen, LinearLayout.LayoutParams(0, dp(48), 1f).also { it.setMargins(dp(4), 0, dp(4), 0) })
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
