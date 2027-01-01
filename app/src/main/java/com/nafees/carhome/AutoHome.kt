package com.nafees.carhome

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

/**
 * Android Auto "Coolwalk" style home: app rail on the left, live map with turn card and ETA in the middle,
 * message / call card and media card on the right. Reuses the map and navigation from NavActivity.
 */
class AutoHomeActivity : NavActivity() {
    override val isHome = true
    override val coolwalk = true
    override val barW = 290
    override val turnW = 178
    override val etaLeft = 12

    private lateinit var noteCard: LinearLayout
    private lateinit var noteApp: TextView
    private lateinit var noteTitle: TextView
    private lateinit var noteText: TextView
    private lateinit var noteBtns: LinearLayout
    private lateinit var clockBig: TextView
    private lateinit var weatherTv: TextView
    private lateinit var mediaCard: FrameLayout
    private lateinit var artImg: ImageView
    private lateinit var mTitle: TextView
    private lateinit var mArtist: TextView
    private lateinit var mProg: View
    private lateinit var mProgBg: FrameLayout
    private lateinit var mPlay: IconView
    private var lastArt: Bitmap? = null
    private lateinit var railView: View
    private lateinit var rightView: View
    private lateinit var mapBox: FrameLayout
    private var expanded = false
    private var builtProvider = "builtin"
    private lateinit var expandBtn: TextView
    private var extIcon: ImageView? = null
    private var extTitle: TextView? = null
    private var extText: TextView? = null
    private var extSpeed: TextView? = null
    private var extHint: TextView? = null
    private var lam: android.app.LocalActivityManager? = null
    private var huHost: FrameLayout? = null
    private var huPanel: View? = null
    private var huStatus: TextView? = null
    private var embedded = false
    private var dismissed = ""
    private var shownNote = ""

    private fun panel(): Int = if (pal.dark) 0xF2141A22.toInt() else 0xF2FFFFFF.toInt()

    private fun circleBtn(sizeDp: Int, bg: Int, content: View, onClick: () -> Unit): FrameLayout {
        val f = FrameLayout(this)
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(bg)
        f.background = d
        f.addView(content, FrameLayout.LayoutParams(dp(sizeDp * 3 / 5), dp(sizeDp * 3 / 5), Gravity.CENTER))
        f.setOnClickListener { onClick() }
        f.pressScale()
        return f
    }

    private fun buildRail(): View {
        val rail = LinearLayout(this)
        rail.orientation = LinearLayout.VERTICAL
        rail.gravity = Gravity.CENTER_HORIZONTAL
        rail.setBackgroundColor(if (pal.dark) 0xFF0A0D12.toInt() else 0xFFE9EDF2.toInt())
        rail.setPadding(0, dp(8), 0, dp(8))
        val clk = TextClock(this)
        clk.format12Hour = "h:mm"
        clk.format24Hour = "HH:mm"
        clk.textSize = 17f
        clk.setTextColor(pal.text)
        clk.typeface = android.graphics.Typeface.DEFAULT_BOLD
        clk.gravity = Gravity.CENTER
        rail.addView(clk, LinearLayout.LayoutParams(-1, -2))
        val batt = makeBattery(11f)
        batt.gravity = Gravity.CENTER
        batt.setTextColor(pal.sub)
        rail.addView(batt, LinearLayout.LayoutParams(-1, -2))

        val sz = 46
        fun add(v: View) = rail.addView(v, LinearLayout.LayoutParams(dp(sz), dp(sz)).also { it.topMargin = dp(8) })
        val onAcc = if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt()
        add(circleBtn(sz, 0xFF1DB954.toInt(), IconView(this, "play", 0xFF0B0F14.toInt())) { open(MediaActivity::class.java) })
        add(circleBtn(sz, 0xFF2D7FF9.toInt(), IconView(this, "phone", 0xFFFFFFFF.toInt())) { open(PhoneActivity::class.java) })
        var n = 0
        for (p in Pins.list(this)) {
            if (n >= 2) break
            val ic = try { packageManager.getApplicationIcon(p) } catch (e: Exception) { continue }
            val iv = ImageView(this)
            iv.setImageDrawable(ic)
            iv.setOnClickListener { launchPackage(p) }
            iv.pressScale()
            add(iv)
            n++
        }
        rail.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        add(circleBtn(sz, pal.accent, IconView(this, "mic", onAcc)) { startVoice() })
        add(circleBtn(sz, if (pal.dark) 0x30FFFFFF else 0x22000000, IconView(this, "menu", pal.text)) { open(MenuActivity::class.java) })
        return rail
    }

    private fun buildRight(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(4), dp(8), dp(10), dp(8))

        // message / call / clock card
        noteCard = LinearLayout(this)
        noteCard.orientation = LinearLayout.VERTICAL
        noteCard.background = roundBg(panel(), 22)
        noteCard.setPadding(dp(14), dp(10), dp(14), dp(10))
        noteApp = label("", 12f, pal.sub, true)
        noteTitle = label("", 17f, pal.text, true)
        noteTitle.maxLines = 1
        noteTitle.ellipsize = android.text.TextUtils.TruncateAt.END
        noteText = label("", 14f, pal.sub)
        noteText.maxLines = 2
        noteText.ellipsize = android.text.TextUtils.TruncateAt.END
        clockBig = label("", 34f, pal.text, true)
        weatherTv = label("", 14f, pal.sub)
        weatherTv.includeFontPadding = false
        weatherTv.gravity = Gravity.CENTER_VERTICAL
        noteBtns = LinearLayout(this)
        noteBtns.orientation = LinearLayout.HORIZONTAL
        noteBtns.gravity = Gravity.CENTER_VERTICAL
        noteCard.addView(noteApp)
        noteCard.addView(noteTitle)
        noteCard.addView(noteText)
        noteCard.addView(clockBig)
        noteCard.addView(weatherTv)
        noteCard.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        noteCard.addView(noteBtns, LinearLayout.LayoutParams(-1, dp(40)))
        noteCard.setOnClickListener { if (Link.connected) open(S25Activity::class.java) else open(WeatherActivity::class.java) }
        col.addView(noteCard, LinearLayout.LayoutParams(-1, dp(138)))

        // media card
        mediaCard = FrameLayout(this)
        mediaCard.background = roundBg(panel(), 22)
        mediaCard.clipToOutline = true
        artImg = ImageView(this)
        artImg.scaleType = ImageView.ScaleType.CENTER_CROP
        artImg.alpha = 0.9f
        mediaCard.addView(artImg, FrameLayout.LayoutParams(-1, -1))
        val scrim = View(this)
        scrim.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x22000000, 0xEE000000.toInt()))
        mediaCard.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        val inner = LinearLayout(this)
        inner.orientation = LinearLayout.VERTICAL
        inner.setPadding(dp(14), dp(10), dp(14), dp(10))
        inner.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        mTitle = label("Nothing playing", 18f, 0xFFFFFFFF.toInt(), true)
        mTitle.maxLines = 1
        mTitle.ellipsize = android.text.TextUtils.TruncateAt.END
        mArtist = label("Tap to open music", 14f, 0xFFCCCCCC.toInt())
        mArtist.maxLines = 1
        inner.addView(mTitle)
        inner.addView(mArtist)
        mProgBg = FrameLayout(this)
        mProgBg.setBackgroundColor(0x44FFFFFF)
        mProg = View(this)
        mProg.setBackgroundColor(pal.accent)
        mProgBg.addView(mProg, FrameLayout.LayoutParams(0, -1))
        inner.addView(mProgBg, LinearLayout.LayoutParams(-1, dp(3)).also { it.topMargin = dp(8); it.bottomMargin = dp(8) })
        val ctl = LinearLayout(this)
        ctl.orientation = LinearLayout.HORIZONTAL
        ctl.gravity = Gravity.CENTER
        val white = 0xFFFFFFFF.toInt()
        val onAcc = if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt()
        ctl.addView(circleBtn(46, 0x33FFFFFF, IconView(this, "prev", white)) { mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, LinearLayout.LayoutParams(dp(46), dp(46)))
        mPlay = IconView(this, "play", onAcc)
        ctl.addView(circleBtn(54, pal.accent, mPlay) { mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }, LinearLayout.LayoutParams(dp(54), dp(54)).also { it.setMargins(dp(18), 0, dp(18), 0) })
        ctl.addView(circleBtn(46, 0x33FFFFFF, IconView(this, "next", white)) { mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }, LinearLayout.LayoutParams(dp(46), dp(46)))
        inner.addView(ctl, LinearLayout.LayoutParams(-1, dp(56)))
        mediaCard.addView(inner, FrameLayout.LayoutParams(-1, -1))
        mediaCard.setOnClickListener { open(MediaActivity::class.java) }
        col.addView(mediaCard, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = dp(8) })
        return col
    }

    private fun provider(): String = Prefs.get(this).getString("map_app", "builtin") ?: "builtin"
    private fun pkgOf(p: String) = if (p == "waze") NavNotif.WAZE else NavNotif.GMAPS
    private fun nameOf(p: String) = if (p == "waze") "Waze" else if (p == "auto") "Android Auto" else "Google Maps"

    private fun goTo(q: String) {
        if (q.isBlank()) return
        val e = java.net.URLEncoder.encode(q, "UTF-8")
        val p = builtProvider
        if (!isInstalled(pkgOf(p))) { toast("Install ${nameOf(p)} on this phone first"); return }
        val uri = if (p == "waze") "waze://?q=$e&navigate=yes" else "google.navigation:q=$e"
        safeStart(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).setPackage(pkgOf(p)), "Could not open ${nameOf(p)}")
    }

    private fun notifAccessOn(): Boolean {
        val flat = android.provider.Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(packageName)
    }

    /** Small panel that stands in for the map when Waze or Google Maps is chosen. */
    private fun buildExt(): View {
        val p = builtProvider
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.background = roundBg(panel(), 22)
        col.setPadding(dp(14), dp(12), dp(14), dp(12))
        val brand = if (p == "waze") 0xFF33CCFF.toInt() else 0xFF4285F4.toInt()
        val head = label(nameOf(p), 22f, brand, true)
        head.setPadding(0, 0, dp(100), 0)
        col.addView(head)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.background = roundBg(if (pal.dark) 0x30FFFFFF else 0x14000000, 24)
        row.setPadding(dp(14), 0, dp(4), 0)
        val et = android.widget.EditText(this)
        et.hint = "Where to?"
        et.setHintTextColor(pal.sub)
        et.setTextColor(pal.text)
        et.textSize = 17f
        et.setSingleLine(true)
        et.background = null
        et.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
        et.setOnEditorActionListener { _, _, _ -> goTo(et.text.toString()); true }
        row.addView(et, LinearLayout.LayoutParams(0, -1, 1f))
        row.addView(circleBtn(40, brand, IconView(this, "search", 0xFFFFFFFF.toInt())) { goTo(et.text.toString()) }, LinearLayout.LayoutParams(dp(40), dp(40)))
        col.addView(row, LinearLayout.LayoutParams(-1, dp(48)).also { it.topMargin = dp(10) })

        val live = LinearLayout(this)
        live.orientation = LinearLayout.HORIZONTAL
        live.gravity = Gravity.CENTER_VERTICAL
        live.background = roundBg(if (pal.dark) 0x20FFFFFF else 0x10000000, 18)
        live.setPadding(dp(12), dp(8), dp(12), dp(8))
        val ic = ImageView(this)
        ic.setBackgroundColor(0)
        extIcon = ic
        live.addView(ic, LinearLayout.LayoutParams(dp(60), dp(60)))
        val tc = LinearLayout(this)
        tc.orientation = LinearLayout.VERTICAL
        val t1 = label("Not navigating", 20f, pal.text, true)
        t1.maxLines = 2
        val t2 = label("", 14f, pal.sub)
        t2.maxLines = 2
        extTitle = t1
        extText = t2
        tc.addView(t1)
        tc.addView(t2)
        live.addView(tc, LinearLayout.LayoutParams(0, -2, 1f).also { it.leftMargin = dp(12) })
        val sp = label("0", 22f, pal.text, true)
        sp.gravity = Gravity.CENTER
        sp.background = roundBg(if (pal.dark) 0x30FFFFFF else 0x18000000, 28)
        extSpeed = sp
        live.addView(sp, LinearLayout.LayoutParams(dp(56), dp(56)))
        col.addView(live, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = dp(10) })

        val hint = label("", 12f, pal.sub)
        extHint = hint
        col.addView(hint, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(6) })

        val open = label("Open ${nameOf(p)} full screen", 16f, 0xFFFFFFFF.toInt(), true)
        open.gravity = Gravity.CENTER
        open.background = roundBg(brand, 24)
        open.setOnClickListener { openExternal() }
        open.pressScale()
        col.addView(open, LinearLayout.LayoutParams(-1, dp(46)).also { it.topMargin = dp(8) })
        return col
    }

    private fun huState(): String = try {
        when (com.andrerinas.openheadunit.App.provide(this).commManager.connectionState.value.javaClass.simpleName) {
            "Disconnected" -> "Waiting for your phone"
            "TransportStarted" -> "Connected"
            "Connected", "StartingTransport", "HandshakeComplete" -> "Connecting\u2026"
            else -> "Waiting for your phone"
        }
    } catch (e: Throwable) { "Starting\u2026" }

    private fun huConnected() = huState() == "Connected"

    /** Panel shown while no phone is projecting; the picture replaces it as soon as a session starts. */
    private fun buildHuPanel(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.background = roundBg(panel(), 22)
        col.setPadding(dp(14), dp(12), dp(14), dp(12))
        val head = label("Android Auto  \u2022  CarPlay", 20f, pal.accent, true)
        head.setPadding(0, 0, dp(100), 0)
        col.addView(head)
        val st = label("Waiting for your phone", 22f, pal.text, true)
        huStatus = st
        col.addView(st, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(10) })
        col.addView(label("Plug the phone in by USB, or start wireless / self mode. The picture appears here by itself.", 13f, pal.sub).also { it.maxLines = 4 }, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        fun big(t: String, bg: Int, fg: Int, f: () -> Unit) {
            val b = label(t, 16f, fg, true)
            b.gravity = Gravity.CENTER
            b.background = roundBg(bg, 24)
            b.setOnClickListener { f() }
            b.pressScale()
            col.addView(b, LinearLayout.LayoutParams(-1, dp(46)).also { it.topMargin = dp(8) })
        }
        val onAcc = if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt()
        val tg = label("", 16f, pal.text, true)
        tg.gravity = Gravity.CENTER
        fun paint() { tg.text = "Auto-start Android Auto:  " + (if (AaAuto.on(this)) "ON" else "OFF"); tg.background = roundBg(if (AaAuto.on(this)) pal.accent and 0x00FFFFFF or 0x66000000 else (if (pal.dark) 0x30FFFFFF else 0x22000000), 24) }
        paint()
        tg.setOnClickListener { AaAuto.set(this, !AaAuto.on(this)); paint() }
        tg.pressScale()
        col.addView(tg, LinearLayout.LayoutParams(-1, dp(46)).also { it.topMargin = dp(8) })
        big("Show Android Auto", pal.accent, onAcc) { showHu() }
        big("Connection options, self mode, CarPlay", if (pal.dark) 0x30FFFFFF else 0x22000000, pal.text) { openHeadunitHome() }
        return col
    }

    private fun openHeadunitHome() {
        safeStart(Intent(this, com.andrerinas.openheadunit.main.MainActivity::class.java), "Headunit could not open")
    }

    /** Show the projection inside the widget (or full screen when embedding is off or fails). */
    private fun showHu(): Boolean {
        if (Prefs.get(this).getString("hu_embed", "on") == "off") {
            safeStart(com.andrerinas.openheadunit.aap.AapProjectionActivity.intent(this), "Android Auto could not open")
            return true
        }
        return embedHu()
    }

    private fun embedHu(): Boolean {
        val l = lam ?: return false
        val host = huHost ?: return false
        if (embedded) return true
        return try {
            val intent = Intent(this, com.andrerinas.openheadunit.aap.AapProjectionActivity::class.java)
            intent.putExtra(com.andrerinas.openheadunit.aap.AapProjectionActivity.EXTRA_FOCUS, true)
            val w = l.startActivity("hu", intent) ?: return false
            host.removeAllViews()
            host.addView(w.decorView, FrameLayout.LayoutParams(-1, -1))
            host.visibility = View.VISIBLE
            huPanel?.visibility = View.GONE
            l.dispatchResume()
            embedded = true
            true
        } catch (e: Throwable) {
            toast("Android Auto could not be shown here: " + (e.message ?: e.javaClass.simpleName))
            false
        }
    }

    private fun closeHu() {
        try { lam?.destroyActivity("hu", true) } catch (e: Throwable) { }
        huHost?.removeAllViews()
        huHost?.visibility = View.GONE
        huPanel?.visibility = View.VISIBLE
        embedded = false
    }

    private var autoExpanded = false

    private fun updateHu() {
        huStatus?.text = huState()
        // give the phone picture the whole screen while it is connected, put the panels back afterwards
        if (embedded && !expanded && !autoExpanded) { expanded = true; autoExpanded = true; applyExpanded() }
        else if (!embedded && autoExpanded) { expanded = false; autoExpanded = false; applyExpanded() }
        if (embedded) {
            val act = try { lam?.getActivity("hu") } catch (e: Throwable) { null }
            if (act == null || act.isFinishing) closeHu()
        }
    }

    private fun openExternal() {
        if (builtProvider == "auto") { showHu(); return }
        val pk = pkgOf(builtProvider)
        if (!launchPackage(pk)) toast("${nameOf(builtProvider)} is not installed on this phone")
    }

    private fun applyExpanded() {
        railView.visibility = if (expanded) View.GONE else View.VISIBLE
        rightView.visibility = if (expanded) View.GONE else View.VISIBLE
        val lp = mapBox.layoutParams as FrameLayout.LayoutParams
        lp.leftMargin = if (expanded) 0 else dp(78)
        lp.rightMargin = if (expanded) 0 else dp(304)
        mapBox.layoutParams = lp
        expandBtn.text = if (expanded) "\u2921" else "\u2922"
    }

    override fun buildContent(): View {
        builtProvider = provider()
        val mapPart = super.buildContent()
        val root = FrameLayout(this)
        val railW = dp(78)
        val rightW = dp(304)
        mapBox = FrameLayout(this)
        mapBox.addView(mapPart, FrameLayout.LayoutParams(-1, -1))
        if (builtProvider == "auto") {
            mapPart.visibility = View.GONE
            val l = android.app.LocalActivityManager(this, true)
            l.dispatchCreate(null)
            lam = l
            val host = FrameLayout(this)
            host.visibility = View.GONE
            huHost = host
            val panelView = buildHuPanel()
            huPanel = panelView
            mapBox.addView(panelView, FrameLayout.LayoutParams(-1, -1).also { it.setMargins(dp(8), dp(8), dp(8), dp(8)) })
            mapBox.addView(host, FrameLayout.LayoutParams(-1, -1))
        } else if (builtProvider != "builtin") {
            mapPart.visibility = View.GONE
            mapBox.addView(buildExt(), FrameLayout.LayoutParams(-1, -1).also { it.setMargins(dp(8), dp(8), dp(8), dp(8)) })
        }
        // provider switch + expand, top right of the map area
        val tools = LinearLayout(this)
        tools.orientation = LinearLayout.HORIZONTAL
        val pv = label(if (builtProvider == "waze") "W" else if (builtProvider == "google") "G" else if (builtProvider == "auto") "A" else "\uD83D\uDDFA", 18f, pal.text, true)
        pv.gravity = Gravity.CENTER
        pv.background = roundBg(panel(), 22)
        pv.elevation = dp(6).toFloat()
        pv.setOnClickListener {
            val nx = when (builtProvider) { "builtin" -> "waze"; "waze" -> "google"; "google" -> "auto"; else -> "builtin" }
            Prefs.get(this).edit().putString("map_app", nx).apply()
            toast("Map: " + (if (nx == "builtin") "built-in" else if (nx == "auto") "Android Auto" else nameOf(nx)))
            recreate()
        }
        pv.pressScale()
        tools.addView(pv, LinearLayout.LayoutParams(dp(44), dp(44)).also { it.rightMargin = dp(6) })
        expandBtn = label("\u2922", 22f, pal.text, true)
        expandBtn.gravity = Gravity.CENTER
        expandBtn.background = roundBg(panel(), 22)
        expandBtn.elevation = dp(6).toFloat()
        expandBtn.setOnClickListener {
            if (builtProvider == "builtin" || builtProvider == "auto") { expanded = !expanded; autoExpanded = false; applyExpanded() } else openExternal()
        }
        expandBtn.pressScale()
        tools.addView(expandBtn, LinearLayout.LayoutParams(dp(44), dp(44)))
        mapBox.addView(tools, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(0, dp(10), dp(10), 0) })

        railView = buildRail()
        rightView = buildRight()
        root.addView(mapBox, FrameLayout.LayoutParams(-1, -1).also { it.leftMargin = railW; it.rightMargin = rightW })
        root.addView(railView, FrameLayout.LayoutParams(railW, -1, Gravity.START))
        root.addView(rightView, FrameLayout.LayoutParams(rightW, -1, Gravity.END))
        return root
    }

    private fun updateExt() {
        val t = extTitle ?: return
        val info = NavNotif.get(pkgOf(builtProvider))
        extSpeed?.text = Trip.shownKmh().toInt().toString()
        if (info != null) {
            t.text = if (info.title.isNotBlank()) info.title else info.text
            extText?.text = if (info.title.isNotBlank()) info.text + (if (info.sub.isNotBlank()) "\n" + info.sub else "") else info.sub
            val b = info.icon
            if (b != null) extIcon?.setImageBitmap(b) else extIcon?.setImageDrawable(null)
        } else {
            t.text = "Not navigating"
            extText?.text = "Type a place above, or open ${nameOf(builtProvider)}"
            extIcon?.setImageDrawable(null)
        }
        extHint?.text = if (notifAccessOn()) "" else "Allow notification access for Car Home (Settings) to see turn info here"
    }

    private fun btn(text: String, bg: Int, fg: Int, w: Int, onClick: () -> Unit): TextView {
        val t = label(text, 14f, fg, true)
        t.gravity = Gravity.CENTER
        t.background = roundBg(bg, 20)
        t.setOnClickListener { onClick() }
        t.pressScale()
        noteBtns.addView(t, LinearLayout.LayoutParams(dp(w), dp(38)).also { it.rightMargin = dp(8) })
        return t
    }

    private fun updateNote() {
        val ring = Link.ringing
        val n = Link.noteList().maxByOrNull { it.time }
        val show = if (n != null && n.key != dismissed) n else null
        val key = if (ring) "ring" else show?.key ?: "none"
        if (key == shownNote) { if (key == "none") updateClock(); return }
        shownNote = key
        noteBtns.removeAllViews()
        val onAcc = if (pal.dark) 0xFF0B0F14.toInt() else 0xFFFFFFFF.toInt()
        val hideInfo = { v: Int -> noteApp.visibility = v; noteTitle.visibility = v; noteText.visibility = v }
        if (ring) {
            hideInfo(View.VISIBLE)
            clockBig.visibility = View.GONE; weatherTv.visibility = View.GONE
            noteApp.text = "INCOMING CALL"
            noteTitle.text = "Call on your phone"
            noteText.text = ""
            btn("Answer", 0xFF1DB954.toInt(), 0xFF0B0F14.toInt(), 100) { Link.send("answer") }
            btn("Decline", 0xFFD93A3A.toInt(), 0xFFFFFFFF.toInt(), 100) { Link.send("reject") }
        } else if (show != null) {
            hideInfo(View.VISIBLE)
            clockBig.visibility = View.GONE; weatherTv.visibility = View.GONE
            noteApp.text = show.app.uppercase()
            noteTitle.text = if (show.title.isNotBlank()) show.title else show.app
            noteText.text = show.text
            btn("Dismiss", if (pal.dark) 0x30FFFFFF else 0x22000000, pal.text, 96) { dismissed = show.key; shownNote = ""; updateNote() }
            btn("Open", pal.accent, onAcc, 80) { open(S25Activity::class.java) }
        } else {
            hideInfo(View.GONE)
            clockBig.visibility = View.VISIBLE; weatherTv.visibility = View.VISIBLE
            updateClock()
        }
    }

    private fun updateClock() {
        val now = java.util.Date()
        clockBig.text = java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(now)
        weatherTv.text = Weather.summaryIcon(this) + "  " + Weather.summary(this)
    }

    private fun updateMedia() {
        if (NowPlaying.active(this)) {
            mTitle.text = NowPlaying.title(this) ?: "Playing"
            mArtist.text = NowPlaying.artist(this) ?: ""
            mPlay.set(if (NowPlaying.playing(this)) "pause" else "play")
            val d = NowPlaying.duration(this)
            val frac = if (d > 0) (NowPlaying.position(this).toFloat() / d).coerceIn(0f, 1f) else 0f
            val lp = mProg.layoutParams
            lp.width = (mProgBg.width * frac).toInt()
            mProg.layoutParams = lp
            val b = NowPlaying.art(this)
            if (b !== lastArt) { lastArt = b; if (b != null) artImg.setImageBitmap(b) else artImg.setImageDrawable(null) }
        } else {
            mTitle.text = "Nothing playing"
            mArtist.text = "Tap to open music"
            mPlay.set("play")
            if (lastArt != null) { lastArt = null; artImg.setImageDrawable(null) }
            val lp = mProg.layoutParams
            lp.width = 0
            mProg.layoutParams = lp
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            try { updateNote(); updateMedia(); if (builtProvider == "auto") updateHu() else if (builtProvider != "builtin") updateExt() } catch (e: Exception) { }
            ui.postDelayed(this, 700)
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

    override fun onPause() {
        com.andrerinas.openheadunit.HuBridge.embedHandler = null
        try { lam?.dispatchPause(isFinishing) } catch (e: Throwable) { }
        super.onPause()
    }

    override fun onStop() {
        try { lam?.dispatchStop() } catch (e: Throwable) { }
        super.onStop()
    }

    override fun onDestroy() {
        try { lam?.dispatchDestroy(isFinishing) } catch (e: Throwable) { }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (provider() != builtProvider) { recreate(); return }
        CrashLog.showIfAny(this)
        AaAuto.sync(this)
        if (builtProvider == "auto") {
            try { lam?.dispatchResume() } catch (e: Throwable) { }
            if (Prefs.get(this).getString("hu_embed", "on") == "on") {
                com.andrerinas.openheadunit.HuBridge.embedHandler = { runOnUiThread { embedHu() }; true }
            }
        }
        shownNote = ""
        ui.post(tick)
        OverlayService.suppressed = false
        OverlayService.sync(this)
        Obd.autoConnect(this)
        if (System.currentTimeMillis() - Weather.updatedAt(this) > 30 * 60 * 1000L) Weather.fetch(this) { }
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
        ui.postDelayed({ openHeadunitHome() }, 1500)
    }
}
