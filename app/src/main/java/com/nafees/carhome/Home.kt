package com.nafees.carhome

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

class HomeActivity : BaseActivity() {
    override val showBack = false
    private lateinit var weatherText: TextView
    private lateinit var pinRow: LinearLayout

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(10), dp(6), dp(10), dp(8))

        // top bar: clock, date, weather, settings
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        val clock = TextClock(this)
        clock.format24Hour = "HH:mm"
        clock.format12Hour = "HH:mm"
        clock.textSize = 40f
        clock.setTextColor(pal.text)
        clock.typeface = android.graphics.Typeface.DEFAULT_BOLD
        bar.addView(clock)
        val date = TextClock(this)
        date.format24Hour = "EEE, d MMM"
        date.format12Hour = "EEE, d MMM"
        date.textSize = 16f
        date.setTextColor(pal.sub)
        date.setPadding(dp(14), 0, 0, 0)
        bar.addView(date)
        val spacer = View(this)
        bar.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
        weatherText = label("", 18f, pal.text, true)
        weatherText.background = pressable(pal.card, pal.accent, 12)
        weatherText.setPadding(dp(14), dp(8), dp(14), dp(8))
        weatherText.setOnClickListener { startActivity(Intent(this, WeatherActivity::class.java)) }
        bar.addView(weatherText)
        val gear = label("\u2699", 24f, pal.text)
        gear.gravity = Gravity.CENTER
        gear.background = pressable(pal.card, pal.accent, 12)
        gear.setPadding(dp(14), dp(4), dp(14), dp(4))
        gear.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        val glp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        glp.leftMargin = dp(8)
        bar.addView(gear, glp)
        root.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58)))

        // two rows of tiles
        val tiles1 = listOf(
            tile(pal, "\uD83E\uDDED", "Dashboard", "speed & trip") { startActivity(Intent(this, DashboardActivity::class.java)) },
            tile(pal, "\uD83C\uDFB5", "Music", "play & control") { startActivity(Intent(this, MediaActivity::class.java)) },
            tile(pal, "\uD83D\uDCDE", "Phone", "calls & contacts") { startActivity(Intent(this, PhoneActivity::class.java)) },
            tile(pal, "\u26C5", "Weather", "forecast") { startActivity(Intent(this, WeatherActivity::class.java)) }
        )
        val tiles2 = listOf(
            tile(pal, "\uD83D\uDDFA\uFE0F", "Navigate", "Waze / Maps") { openNavigation() },
            tile(pal, "\uD83D\uDD27", "Car data", "OBD2 live") { startActivity(Intent(this, ObdActivity::class.java)) },
            tile(pal, "\uD83E\uDDE9", "Apps", "hold to pin") { startActivity(Intent(this, AppsActivity::class.java)) },
            tile(pal, "\uD83C\uDFA8", "Theme", themeName()) { cycleTheme() }
        )
        for (row in listOf(tiles1, tiles2)) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            for (t in row) {
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                r.addView(t, lp)
            }
            root.addView(r, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }

        // pinned apps
        val scroll = HorizontalScrollView(this)
        scroll.isHorizontalScrollBarEnabled = false
        pinRow = LinearLayout(this)
        pinRow.orientation = LinearLayout.HORIZONTAL
        pinRow.gravity = Gravity.CENTER_VERTICAL
        scroll.addView(pinRow)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)))
        return root
    }

    override fun onResume() {
        super.onResume()
        weatherText.text = Weather.summaryIcon(this) + "  " + Weather.summary(this)
        fillPins()
        if (System.currentTimeMillis() - Weather.updatedAt(this) > 30 * 60 * 1000L) {
            Weather.fetch(this) { ok -> if (ok) ui.post { weatherText.text = Weather.summaryIcon(this) + "  " + Weather.summary(this) } }
        }
    }

    private fun fillPins() {
        pinRow.removeAllViews()
        val pm = packageManager
        val pins = Pins.list(this).filter { isInstalled(it) }
        if (pins.isEmpty()) {
            pinRow.addView(label("Hold an app in Apps to pin it here", 14f, pal.sub))
            return
        }
        for (pkg in pins) {
            val chip = LinearLayout(this)
            chip.orientation = LinearLayout.HORIZONTAL
            chip.gravity = Gravity.CENTER_VERTICAL
            chip.background = pressable(pal.card, pal.accent, 14)
            chip.setPadding(dp(12), dp(4), dp(16), dp(4))
            val icon = ImageView(this)
            try { icon.setImageDrawable(pm.getApplicationIcon(pkg)) } catch (e: Exception) { /* no icon */ }
            chip.addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)))
            val name = try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
            val t = label(name, 15f, pal.text, true)
            t.setPadding(dp(8), 0, 0, 0)
            chip.addView(t)
            chip.setOnClickListener { launchPackage(pkg) }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
            lp.setMargins(dp(4), dp(4), dp(4), dp(4))
            pinRow.addView(chip, lp)
        }
    }

    private fun themeName(): String = when (Prefs.get(this).getString("theme", "auto")) {
        "day" -> "day"
        "night" -> "night"
        "amoled" -> "black"
        else -> "auto day/night"
    }

    private fun cycleTheme() {
        val order = listOf("auto", "day", "night", "amoled")
        val cur = Prefs.get(this).getString("theme", "auto") ?: "auto"
        val next = order[(order.indexOf(cur) + 1) % order.size]
        Prefs.get(this).edit().putString("theme", next).apply()
        recreate()
    }

    private fun openNavigation() {
        for (pkg in listOf("com.waze", "com.google.android.apps.maps")) {
            if (launchPackage(pkg)) return
        }
        safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")), "No navigation app installed. Install Waze or Google Maps.")
    }
}

private class AppItem(val label: String, val pkg: String, val icon: Drawable)

class AppsActivity : BaseActivity() {
    override val screenTitle = "Apps  (hold an app to pin or unpin it on the home screen)"

    override fun buildContent(): View {
        val pm = packageManager
        val query = Intent(Intent.ACTION_MAIN)
        query.addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(query, 0)
            .map { AppItem(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
            .filter { it.pkg != packageName }
            .sortedBy { it.label.lowercase() }
        val grid = GridView(this)
        grid.numColumns = 6
        grid.stretchMode = GridView.STRETCH_COLUMN_WIDTH
        grid.verticalSpacing = dp(6)
        grid.setPadding(dp(8), dp(2), dp(8), dp(8))
        val ctx: Context = this
        grid.adapter = object : BaseAdapter() {
            override fun getCount(): Int = apps.size
            override fun getItem(position: Int): Any = apps[position]
            override fun getItemId(position: Int): Long = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val a = apps[position]
                val cell = LinearLayout(ctx)
                cell.orientation = LinearLayout.VERTICAL
                cell.gravity = Gravity.CENTER
                cell.setPadding(dp(4), dp(8), dp(4), dp(8))
                cell.background = pressable(pal.bg, pal.card, 12)
                val img = ImageView(ctx)
                img.setImageDrawable(a.icon)
                cell.addView(img, LinearLayout.LayoutParams(dp(52), dp(52)))
                val pinned = Pins.list(ctx).contains(a.pkg)
                val t = label((if (pinned) "\uD83D\uDCCC " else "") + a.label, 12f, pal.text)
                t.gravity = Gravity.CENTER
                t.maxLines = 2
                cell.addView(t)
                cell.setOnClickListener { launchPackage(a.pkg) }
                cell.setOnLongClickListener {
                    val now = Pins.toggle(ctx, a.pkg)
                    toast(if (now) "${a.label} pinned to the home screen" else "${a.label} unpinned")
                    (grid.adapter as BaseAdapter).notifyDataSetChanged()
                    true
                }
                return cell
            }
        }
        return grid
    }
}

class PhoneActivity : BaseActivity() {
    override val screenTitle = "Phone"

    override fun buildContent(): View {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(dp(10), dp(6), dp(10), dp(10))
        val items = listOf(
            tile(pal, "\u2328\uFE0F", "Keypad", "dial a number") { safeStart(Intent(Intent.ACTION_DIAL)) },
            tile(pal, "\uD83D\uDC64", "Contacts", "") {
                safeStart(Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI))
            },
            tile(pal, "\uD83D\uDD52", "Recent calls", "") {
                val i = Intent(Intent.ACTION_VIEW)
                i.type = "vnd.android.cursor.dir/calls"
                safeStart(i)
            }
        )
        for (t in items) {
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            lp.setMargins(dp(5), dp(5), dp(5), dp(5))
            row.addView(t, lp)
        }
        return row
    }
}
