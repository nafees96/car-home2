package com.nafees.carhome

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridLayout
import android.widget.GridView
import android.widget.ScrollView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

class HomeActivity : BaseActivity() {
    override val showBack = false
    override val isHome = true
    private lateinit var pager: Pager
    private lateinit var dots: TextView
    private var views: List<WView> = emptyList()
    private var ticks = 0

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(8), dp(2), dp(8), dp(4))

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(View(this), LinearLayout.LayoutParams(dp(190), 1))
        dots = label("", 16f, pal.sub)
        dots.gravity = Gravity.CENTER
        top.addView(dots, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fun small(t: String, onClick: () -> Unit): TextView {
            val b = label(t, 20f, pal.text)
            b.gravity = Gravity.CENTER
            b.background = pressable(pal.card, pal.accent, 12)
            b.setOnClickListener { onClick() }
            return b
        }
        val lp1 = LinearLayout.LayoutParams(dp(44), dp(34))
        lp1.leftMargin = dp(4)
        top.addView(small("\u270E") { open(WidgetEditActivity::class.java) }, lp1)
        top.addView(small("\uD83D\uDCF1") { safeStart(Intent(android.provider.Settings.ACTION_SETTINGS)) }, LinearLayout.LayoutParams(dp(44), dp(34)).also { it.leftMargin = dp(4) })
        top.addView(small("\uD83C\uDFA8") { open(ThemesActivity::class.java) }, LinearLayout.LayoutParams(dp(44), dp(34)).also { it.leftMargin = dp(4) })
        top.addView(small("\u2699") { open(SettingsActivity::class.java) }, LinearLayout.LayoutParams(dp(44), dp(34)).also { it.leftMargin = dp(4) })
        root.addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)))

        pager = Pager(this)
        pager.onPage = { cur, total ->
            val sb = StringBuilder()
            for (k in 0 until total) sb.append(if (k == cur) "\u25CF " else "\u25CB ")
            dots.text = sb.toString().trim()
        }
        root.addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun rebuild() {
        val items = Widgets.load(this)
        val pages = Widgets.pages(items)
        val built = ArrayList<WView>()
        val pageViews = ArrayList<View>()
        for (pg in pages) {
            val grid = GridLayout(this)
            grid.columnCount = 4
            grid.rowCount = 2
            for ((item, r, c) in pg) {
                val wv = Widgets.build(this, pal, item.id)
                built.add(wv)
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(r, item.h.coerceIn(1, 2), GridLayout.FILL, 1f),
                    GridLayout.spec(c, item.w.coerceIn(1, 4), GridLayout.FILL, 1f)
                )
                lp.width = 0
                lp.height = 0
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                grid.addView(wv.view, lp)
            }
            pageViews.add(grid)
        }
        if (pageViews.isEmpty()) {
            val t = label("No widgets yet. Tap \u270E to add some.", 20f, pal.sub)
            t.gravity = Gravity.CENTER
            pageViews.add(t)
        }
        views = built
        pager.setPages(pageViews)
    }

    private val refresh = object : Runnable {
        override fun run() {
            for (w in views) { try { w.update() } catch (e: Exception) { /* keep the rest alive */ } }
            ticks++
            if (ticks % 20 == 0) Obd.autoConnect(this@HomeActivity)
            ui.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        handleAutostart(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutostart(intent)
    }

    /** PhoneLink starts us with autostart=true when the car connects: bring up Headunit Reloaded for the S25. */
    private fun handleAutostart(i: Intent?) {
        if (i == null || !i.getBooleanExtra("autostart", false)) return
        i.removeExtra("autostart")
        val p = Prefs.get(this)
        if (!p.getBoolean("auto_hr", true)) return
        val now = System.currentTimeMillis()
        if (now - p.getLong("auto_hr_t", 0L) < 30000L) return
        p.edit().putLong("auto_hr_t", now).apply()
        ui.postDelayed({ if (isInstalled("gb.xxy.hr")) launchPackage("gb.xxy.hr") }, 1500)
    }

    override fun onResume() {
        super.onResume()
        rebuild()
        ui.post(refresh)
        Obd.autoConnect(this)
        if (System.currentTimeMillis() - Weather.updatedAt(this) > 30 * 60 * 1000L) {
            Weather.fetch(this) { }
        }
    }
}

private data class Entry(val icon: String, val title: String, val sub: String, val action: () -> Unit)

class MenuActivity : BaseActivity() {
    override val screenTitle = "All screens"

    override fun buildContent(): View {
        val sv = ScrollView(this)
        val grid = GridLayout(this)
        grid.columnCount = 4
        grid.setPadding(dp(8), dp(2), dp(8), dp(8))
        val entries = listOf(
            Entry("\uD83E\uDDED", "Dashboard", "speed & trip") { open(DashboardActivity::class.java) },
            Entry("\uD83C\uDFB5", "Music", "art & control") { open(MediaActivity::class.java) },
            Entry("\uD83D\uDCDE", "Phone", "calls & contacts") { open(PhoneActivity::class.java) },
            Entry("\u26C5", "Weather", "forecast") { open(WeatherActivity::class.java) },
            Entry("\uD83D\uDDFA\uFE0F", "Navigate", "Waze / Maps") { navigate() },
            Entry("\uD83D\uDD27", "Car data", "OBD2 live") { open(ObdActivity::class.java) },
            Entry("\uD83E\uDDE9", "Apps", "hold to pin") { open(AppsActivity::class.java) },
            Entry("\uD83D\uDCF1", "Android Auto", "from your S25") {
                if (!launchPackage("gb.xxy.hr")) toast("Install Headunit Reloaded to use Android Auto from your S25")
            },
            Entry("\uD83D\uDCC8", "Trips", "history & awards") { open(TripsActivity::class.java) },
            Entry("\uD83D\uDEE0\uFE0F", "Service", "maintenance") { open(ServiceActivity::class.java) },
            Entry("\u270E", "Widgets", "customize home") { open(WidgetEditActivity::class.java) },
            Entry("\uD83C\uDFA8", "Themes", "looks & moods") { open(ThemesActivity::class.java) },
            Entry("\uD83D\uDCF1", "Phone settings", "Wi-Fi, display\u2026") { safeStart(Intent(android.provider.Settings.ACTION_SETTINGS)) },
            Entry("\u2699\uFE0F", "Settings", "Car Home options") { open(SettingsActivity::class.java) }
        )
        for ((icon, title, sub, action) in entries) {
            val t = tile(pal, icon, title, sub) { action() }
            val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f))
            lp.width = 0
            lp.height = dp(112)
            lp.setMargins(dp(4), dp(4), dp(4), dp(4))
            grid.addView(t, lp)
        }
        sv.addView(grid)
        return sv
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
