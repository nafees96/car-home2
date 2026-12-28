package com.nafees.carhome

import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TripsActivity : BaseActivity() {
    override val screenTitle = "Trips & achievements"

    private class Award(val icon: String, val name: String, val how: String, val done: Boolean)

    override fun buildContent(): View {
        val p = Prefs.get(this)
        val imp = p.getString("units", "kmh") == "mph"
        val k = if (imp) 0.621371f else 1f
        val unit = if (imp) "mi" else "km"
        val lifeKm = Stats.lifetimeM(this) / 1000f
        val trips = p.getInt("life_trips", 0)
        val top = maxOf(p.getFloat("life_max", 0f), Trip.maxKmh)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setPadding(dp(10), dp(2), dp(10), dp(8))

        // left: totals and awards
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        val totals = label(
            String.format("Total  %.0f %s\nTrips  %d\nTop speed  %d %s/h", lifeKm * k, unit, trips, (top * k).toInt(), if (imp) "m" else "km"),
            18f, pal.text, true
        )
        totals.background = roundBg(pal.card, 16)
        totals.setPadding(dp(14), dp(10), dp(14), dp(10))
        left.addView(totals, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val awards = listOf(
            Award("\uD83D\uDE97", "First trip", "Save one trip", trips >= 1),
            Award("\uD83D\uDEE3\uFE0F", "Road warrior", "10 trips", trips >= 10),
            Award("\uD83C\uDFC1", "Regular", "50 trips", trips >= 50),
            Award("\uD83D\uDCCD", "100 km", "Drive 100 km in total", lifeKm >= 100),
            Award("\uD83C\uDF0D", "1 000 km", "Drive 1 000 km in total", lifeKm >= 1000),
            Award("\uD83C\uDF1F", "10 000 km", "Drive 10 000 km in total", lifeKm >= 10000),
            Award("\u26A1", "Fast one", "Reach 100 km/h", top >= 100),
            Award("\uD83D\uDE80", "Motorway", "Reach 140 km/h", top >= 140)
        )
        val sv = ScrollView(this)
        val al = LinearLayout(this)
        al.orientation = LinearLayout.VERTICAL
        for (a in awards) {
            val t = label((if (a.done) a.icon else "\uD83D\uDD12") + "  " + a.name + "   \u2022 " + a.how, 15f, if (a.done) pal.text else pal.sub, a.done)
            t.setPadding(dp(8), dp(5), dp(8), dp(5))
            al.addView(t)
        }
        sv.addView(al)
        val slp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        slp.topMargin = dp(6)
        left.addView(sv, slp)
        val llp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        llp.setMargins(dp(4), dp(4), dp(4), dp(4))
        root.addView(left, llp)

        // right: history
        val hist = ScrollView(this)
        val hl = LinearLayout(this)
        hl.orientation = LinearLayout.VERTICAL
        hl.setPadding(dp(10), dp(8), dp(10), dp(8))
        hl.background = roundBg(pal.card, 16)
        hl.addView(label("Trip history", 18f, pal.text, true))
        val arr: JSONArray = Stats.trips(this)
        if (arr.length() == 0) hl.addView(label("No saved trips yet.\nOpen Dashboard and tap \u201CSave & reset trip\u201D after a drive.", 14f, pal.sub))
        val fmt = SimpleDateFormat("EEE d MMM  HH:mm", Locale.getDefault())
        for (i in 0 until arr.length()) {
            val o: JSONObject = arr.optJSONObject(i) ?: continue
            val mins = o.optLong("ms") / 60000L
            val line = String.format(
                "%s\n%.1f %s  \u2022  top %d  \u2022  %d:%02d h",
                fmt.format(Date(o.optLong("t"))), o.optDouble("d") / 1000.0 * k, unit, (o.optDouble("max") * k).toInt(), mins / 60, mins % 60
            )
            val t = label(line, 14f, pal.text)
            t.setPadding(0, dp(7), 0, dp(7))
            hl.addView(t)
        }
        hist.addView(hl)
        val hlp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        hlp.setMargins(dp(4), dp(4), dp(4), dp(4))
        root.addView(hist, hlp)
        return root
    }
}

class ServiceActivity : BaseActivity() {
    override val screenTitle = "Service & maintenance"
    private lateinit var list: LinearLayout

    private fun load(): JSONArray {
        val raw = Prefs.get(this).getString("svc", null)
        if (raw != null) try { return JSONArray(raw) } catch (e: Exception) { /* fall through to defaults */ }
        val a = JSONArray()
        fun add(name: String, km: Int, months: Int) {
            a.put(JSONObject().put("n", name).put("km", km).put("mo", months).put("lastKm", Stats.odometerKm(this)).put("lastT", System.currentTimeMillis()))
        }
        add("Engine oil & filter", 10000, 12)
        add("Air filter", 20000, 24)
        add("Brake fluid", 40000, 24)
        add("Tyre rotation", 10000, 12)
        add("Brake pads check", 20000, 12)
        return a
    }

    private fun save(a: JSONArray) { Prefs.get(this).edit().putString("svc", a.toString()).apply() }

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(14), dp(2), dp(14), dp(8))
        val sv = ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        sv.addView(list)
        root.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val add = label("+ Add reminder", 17f, pal.text, true)
        add.gravity = Gravity.CENTER
        add.background = pressable(pal.card, pal.accent, 12)
        add.setOnClickListener { addDialog() }
        root.addView(add, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
        render()
        return root
    }

    private fun render() {
        list.removeAllViews()
        val a = load()
        save(a)
        val odo = Stats.odometerKm(this)
        list.addView(label("Odometer: $odo km  (set it in Settings so reminders are accurate)", 13f, pal.sub))
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val leftKm = o.optInt("lastKm") + o.optInt("km") - odo
            val days = (o.optLong("lastT") + o.optInt("mo") * 30L * 86400000L - System.currentTimeMillis()) / 86400000L
            val due = leftKm <= 0 || days <= 0
            val soon = leftKm < 1000 || days < 30
            val status = (if (due) "DUE NOW" else "in $leftKm km or $days days")
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.background = roundBg(pal.card, 12)
            row.setPadding(dp(14), dp(6), dp(8), dp(6))
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.addView(label(o.optString("n"), 17f, pal.text, true))
            col.addView(label("every ${o.optInt("km")} km / ${o.optInt("mo")} months  \u2022  $status", 13f, if (due) 0xFFFF6B6B.toInt() else if (soon) 0xFFFFB066.toInt() else pal.sub))
            row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val done = label("Done", 16f, pal.text, true)
            done.gravity = Gravity.CENTER
            done.background = pressable(pal.bg, pal.accent, 10)
            done.setOnClickListener {
                o.put("lastKm", Stats.odometerKm(this)).put("lastT", System.currentTimeMillis())
                save(a); render()
            }
            row.addView(done, LinearLayout.LayoutParams(dp(76), dp(40)))
            val del = label("\u2715", 16f, pal.sub, true)
            del.gravity = Gravity.CENTER
            del.setOnClickListener {
                val n = JSONArray()
                for (j in 0 until a.length()) if (j != i) n.put(a.get(j))
                save(n); render()
            }
            row.addView(del, LinearLayout.LayoutParams(dp(44), dp(40)))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, dp(4), 0, dp(4))
            list.addView(row, lp)
        }
    }

    private fun addDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)
        val name = EditText(this); name.hint = "What (e.g. Gearbox oil)"
        val km = EditText(this); km.hint = "Every how many km"; km.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        val mo = EditText(this); mo.hint = "Or every how many months"; mo.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        box.addView(name); box.addView(km); box.addView(mo)
        AlertDialog.Builder(this)
            .setTitle("New reminder")
            .setView(box)
            .setPositiveButton("Add") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isEmpty()) return@setPositiveButton
                val a = load()
                a.put(JSONObject().put("n", n).put("km", km.text.toString().toIntOrNull() ?: 10000).put("mo", mo.text.toString().toIntOrNull() ?: 12)
                    .put("lastKm", Stats.odometerKm(this)).put("lastT", System.currentTimeMillis()))
                save(a); render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
