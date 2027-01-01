package com.nafees.carhome

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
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
    private lateinit var editBtn: TextView
    private lateinit var addBtn: TextView
    private var views: List<WView> = emptyList()
    private var ticks = 0
    private var editing = false
    private var firstBuild = true

    private fun wantsAuto() = Prefs.get(this).getString("home_style", "auto") == "auto" && !intent.getBooleanExtra("widgets", false)
    private var forwarded = false

    /** The Android Auto style home is the default; this widget dashboard stays available. */
    private fun forwardToAuto(): Boolean {
        if (!wantsAuto()) return false
        forwarded = true
        val i = Intent(this, AutoHomeActivity::class.java)
        intent.extras?.let { i.putExtras(it) }
        startActivity(i)
        overridePendingTransition(0, 0)
        finish()
        return true
    }

    override fun buildContent(): View {
        if (wantsAuto()) return View(this)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(8), dp(2), dp(8), dp(4))

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val batt = makeBattery(17f)
        batt.setPadding(dp(6), 0, 0, 0)
        top.addView(batt, LinearLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT))
        dots = label("", 15f, pal.sub)
        dots.gravity = Gravity.CENTER
        top.addView(dots, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fun small(t: String, onClick: () -> Unit): TextView {
            val b = label(t, 20f, pal.text)
            b.gravity = Gravity.CENTER
            b.background = pressable(pal.card, pal.accent, 12)
            b.setOnClickListener { onClick() }
            b.pressScale()
            return b
        }
        fun lp() = LinearLayout.LayoutParams(dp(44), dp(34)).also { it.leftMargin = dp(4) }
        addBtn = small("\uFF0B") { addDialog() }
        addBtn.visibility = View.GONE
        top.addView(addBtn, lp())
        editBtn = small("\u270E") { toggleEdit() }
        top.addView(editBtn, lp())
        top.addView(small("\uD83D\uDCF1") { safeStart(Intent(android.provider.Settings.ACTION_SETTINGS)) }, lp())
        top.addView(small("\uD83C\uDFA8") { open(ThemesActivity::class.java) }, lp())
        top.addView(small("\u2699") { open(SettingsActivity::class.java) }, lp())
        root.addView(top, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)))

        pager = Pager(this)
        pager.onPage = { cur, total ->
            if (!editing) {
                val sb = StringBuilder()
                for (k in 0 until total) sb.append(if (k == cur) "\u25CF " else "\u25CB ")
                dots.text = sb.toString().trim()
            }
        }
        root.addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun toggleEdit() {
        editing = !editing
        editBtn.text = if (editing) "\u2713" else "\u270E"
        addBtn.visibility = if (editing) View.VISIBLE else View.GONE
        dots.text = if (editing) "Edit: hold a widget and drag it onto another to swap" else ""
        rebuild()
    }

    private fun addDialog() {
        val names = (Widgets.defs.map { it.name } + "Phone app widgets\u2026").toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Add a widget").setItems(names) { _, which ->
            if (which == Widgets.defs.size) {
                AW.pick(this) { id, info ->
                    val s = AW.cells(this, info)
                    val l = Widgets.load(this)
                    l.add(Widgets.Item("aw:$id", s.first, s.second))
                    Widgets.save(this, l)
                    rebuild()
                    pager.post { pager.smoothScrollTo(pager.getChildAt(0).width, 0) }
                }
                return@setItems
            }
            val d = Widgets.defs[which]
            val items = Widgets.load(this)
            items.add(Widgets.Item(d.id, d.sizes[0].first, d.sizes[0].second))
            Widgets.save(this, items)
            rebuild()
            pager.post { pager.smoothScrollTo(pager.getChildAt(0).width, 0) }
        }.show()
    }

    private fun editBtnView(t: String, onClick: () -> Unit): TextView {
        val b = label(t, 14f, 0xFFFFFFFF.toInt(), true)
        b.gravity = Gravity.CENTER
        b.background = roundBg(0xCC000000.toInt(), 8)
        b.setOnClickListener { onClick() }
        return b
    }

    /** The controls drawn over a widget while editing: move, resize, remove. */
    private fun overlay(index: Int, item: Widgets.Item, name: String): View {
        val f = FrameLayout(this)
        val bg = roundBg(0x99000000.toInt(), 18)
        bg.setStroke(dp(2), pal.accent)
        f.background = bg
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        val nm = label(name, 13f, 0xFFFFFFFF.toInt(), true)
        nm.gravity = Gravity.CENTER
        col.addView(nm)
        col.addView(label("${item.w} \u00D7 ${item.h}", 12f, 0xFFCCCCCC.toInt()).also { it.gravity = Gravity.CENTER })
        fun row(vararg b: TextView): LinearLayout {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER
            for (v in b) r.addView(v, LinearLayout.LayoutParams(dp(34), dp(30)).also { it.setMargins(dp(2), dp(3), dp(2), 0) })
            return r
        }
        fun change(block: (MutableList<Widgets.Item>) -> Unit) {
            val items = Widgets.load(this)
            block(items)
            Widgets.save(this, items)
            rebuild()
        }
        col.addView(row(
            editBtnView("\u25C0") { change { l -> if (index > 0) l.add(index - 1, l.removeAt(index)) } },
            editBtnView("\u25B6") { change { l -> if (index < l.size - 1) l.add(index + 1, l.removeAt(index)) } },
            editBtnView("\u2715") { change { l -> AW.delete(this, l[index].id); l.removeAt(index) } }
        ))
        col.addView(row(
            editBtnView("W\u2212") { change { l -> l[index].w = (l[index].w - 1).coerceAtLeast(1) } },
            editBtnView("W+") { change { l -> l[index].w = (l[index].w + 1).coerceAtMost(4) } },
            editBtnView("H\u2195") { change { l -> l[index].h = if (l[index].h >= 2) 1 else 2 } }
        ))
        f.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // hold and drag onto another widget to swap places
        f.setOnLongClickListener { v ->
            val data = android.content.ClipData.newPlainText("w", index.toString())
            val sb = View.DragShadowBuilder(v)
            if (android.os.Build.VERSION.SDK_INT >= 24) v.startDragAndDrop(data, sb, null, 0) else @Suppress("DEPRECATION") v.startDrag(data, sb, null, 0)
            true
        }
        f.setOnDragListener { v, ev ->
            when (ev.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> true
                android.view.DragEvent.ACTION_DRAG_ENTERED -> { v.alpha = 0.6f; true }
                android.view.DragEvent.ACTION_DRAG_EXITED, android.view.DragEvent.ACTION_DRAG_ENDED -> { v.alpha = 1f; true }
                android.view.DragEvent.ACTION_DROP -> {
                    v.alpha = 1f
                    val from = ev.clipData?.getItemAt(0)?.text?.toString()?.toIntOrNull()
                    if (from != null && from != index) change { l -> l.add(index, l.removeAt(from)) }
                    true
                }
                else -> true
            }
        }
        return f
    }

    private fun rebuild() {
        val items = Widgets.load(this)
        val pages = Widgets.pages(items)
        val built = ArrayList<WView>()
        val pageViews = ArrayList<View>()
        var n = 0
        for (pg in pages) {
            val grid = GridLayout(this)
            grid.columnCount = 4
            grid.rowCount = 2
            for ((item, r, c) in pg) {
                val wv = Widgets.build(this, pal, item.id)
                built.add(wv)
                val cell: View
                if (editing) {
                    val wrap = FrameLayout(this)
                    wrap.addView(wv.view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    val idx = items.indexOf(item)
                    wrap.addView(overlay(idx, item, Widgets.def(item.id)?.name ?: (if (AW.isAw(item.id)) AW.nameOf(this, item.id) else item.id)), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    cell = wrap
                } else cell = wv.view
                val lp = GridLayout.LayoutParams(
                    GridLayout.spec(r, item.h.coerceIn(1, 2), GridLayout.FILL, 1f),
                    GridLayout.spec(c, item.w.coerceIn(1, 4), GridLayout.FILL, 1f)
                )
                lp.width = 0
                lp.height = 0
                lp.setMargins(dp(4), dp(4), dp(4), dp(4))
                grid.addView(cell, lp)
                if (firstBuild && !editing) {   // widgets slide up one after another when the screen opens
                    cell.alpha = 0f
                    cell.translationY = dp(24).toFloat()
                    cell.animate().alpha(1f).translationY(0f).setStartDelay(n * 55L).setDuration(380).start()
                }
                n++
            }
            pageViews.add(grid)
        }
        firstBuild = false
        if (pageViews.isEmpty()) {
            val t = label("No widgets yet. Tap \u270E, then \uFF0B to add some.", 20f, pal.sub)
            t.gravity = Gravity.CENTER
            pageViews.add(t)
        }
        views = built
        val keep = pager.scrollX
        pager.setPages(pageViews)
        if (editing && keep > 0) pager.post { pager.scrollTo(keep, 0) }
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
        if (forwardToAuto()) return
        handleAutostart(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (forwardToAuto()) return
        handleAutostart(intent)
    }

    /** PhoneLink starts us with autostart=true when the car connects: bring up Headunit Reloaded for the S25. */
    private fun handleAutostart(i: Intent?) {
        if (i == null || !i.getBooleanExtra("autostart", false)) return
        i.removeExtra("autostart")
        val p = Prefs.get(this)
        if (!AaAuto.on(this) || !p.getBoolean("auto_hr", true)) return
        val now = System.currentTimeMillis()
        if (now - p.getLong("auto_hr_t", 0L) < 30000L) return
        p.edit().putLong("auto_hr_t", now).apply()
        ui.postDelayed({ projection() }, 1500)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (!AW.result(this, requestCode, resultCode, data)) super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onPause() {
        if (forwarded) { super.onPause(); return }
        AW.stop(this)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (forwarded) return
        CrashLog.showIfAny(this)
        AW.start(this)
        rebuild()
        ui.post(refresh)
        OverlayService.suppressed = false
        OverlayService.sync(this)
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
            Entry("\uD83C\uDFE0", "Car home", "Android Auto style") { startActivity(Intent(this, AutoHomeActivity::class.java)) },
            Entry("\uD83D\uDCCA", "Widget dashboard", "your widgets") { startActivity(Intent(this, HomeActivity::class.java).putExtra("widgets", true)) },
            Entry("\uD83D\uDCFB", "Radio", "FM & internet radio") { open(RadioActivity::class.java) },
            Entry("\uD83C\uDFAC", "Video", "phone videos, YouTube") { open(VideoActivity::class.java) },
            Entry("\uD83D\uDCDE", "Phone", "calls & contacts") { open(PhoneActivity::class.java) },
            Entry("\u26C5", "Weather", "forecast") { open(WeatherActivity::class.java) },
            Entry("\uD83E\uDDED", "Map & search", "own map, voice guidance") { open(NavActivity::class.java) },
            Entry("\uD83D\uDDFA\uFE0F", "Waze / Maps", "full apps") { navigate() },
            Entry("\uD83D\uDCF2", "Your phone", "notifications, calls") { open(S25Activity::class.java) },
            Entry("\uD83D\uDD0A", "Sound to phone", "play this phone\u2019s sound via your other phone") {
                if (AudioRelay.active) { AudioRelay.stop(this); toast("Stopped sending sound") }
                else startActivity(Intent(this, AudioRelayAskActivity::class.java))
            },
            Entry("\uD83D\uDD27", "Car data", "OBD2 live") { open(ObdActivity::class.java) },
            Entry("\uD83E\uDDE9", "Apps", "hold to pin") { open(AppsActivity::class.java) },
            Entry("\uD83D\uDCF1", "Android Auto", "Headunit Reloaded") { projection() },
            Entry("\uD83D\uDCC8", "Trips", "history & awards") { open(TripsActivity::class.java) },
            Entry("\uD83D\uDEE0\uFE0F", "Service", "maintenance") { open(ServiceActivity::class.java) },
            Entry("\u270E", "Widgets", "customize home") { open(WidgetEditActivity::class.java) },
            Entry("\uD83C\uDFA8", "Themes", "looks & moods") { open(ThemesActivity::class.java) },
            Entry("\uD83C\uDF9B\uFE0F", "Customize", "colours, wallpaper") { open(CustomizeActivity::class.java) },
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
