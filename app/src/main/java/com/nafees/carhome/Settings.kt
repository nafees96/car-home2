package com.nafees.carhome

import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SettingsActivity : BaseActivity() {
    override val screenTitle = "Settings"

    private fun option(parent: LinearLayout, title: String, key: String, default: String, values: List<Pair<String, String>>, recreateOnChange: Boolean = false) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(label(title, 18f, pal.text), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val b = label("", 17f, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 12)
        b.setPadding(dp(18), dp(10), dp(18), dp(10))
        fun refresh() {
            val cur = Prefs.get(this).getString(key, default) ?: default
            b.text = values.firstOrNull { it.first == cur }?.second ?: values[0].second
        }
        refresh()
        b.setOnClickListener {
            val cur = Prefs.get(this).getString(key, default) ?: default
            val idx = values.indexOfFirst { it.first == cur }
            val next = values[(idx + 1) % values.size].first
            Prefs.get(this).edit().putString(key, next).apply()
            if (recreateOnChange) recreate() else refresh()
        }
        row.addView(b, LinearLayout.LayoutParams(dp(220), LinearLayout.LayoutParams.WRAP_CONTENT))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(5), 0, dp(5))
        parent.addView(row, lp)
    }

    private fun action(parent: LinearLayout, text: String, onClick: () -> Unit) {
        val b: TextView = label(text, 17f, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 12)
        b.setPadding(dp(18), dp(12), dp(18), dp(12))
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(5), 0, dp(5))
        parent.addView(b, lp)
    }

    override fun buildContent(): View {
        val sv = ScrollView(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(4), dp(20), dp(16))
        action(col, "Themes: presets, scenarios, auto-generate") { startActivity(Intent(this, ThemesActivity::class.java)) }
        action(col, "Phone settings (Wi-Fi, display, apps\u2026)") { safeStart(Intent(Settings.ACTION_SETTINGS)) }
        action(col, "Open-apps bar: allow usage access" + (if (Running.hasUsageAccess(this)) "  \u2713" else "")) {
            safeStart(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS), "Open Settings > Apps > Special access > Usage access yourself")
        }
        option(col, "Theme", "theme", "auto", listOf("auto" to "Auto day/night", "day" to "Always day", "night" to "Always night", "amoled" to "Black"), true)
        option(col, "Accent colour", "accent", "blue", listOf("blue" to "Blue", "red" to "Red", "green" to "Green", "purple" to "Purple", "orange" to "Orange", "white" to "White"), true)
        option(col, "Gauge style", "gauge_style", "arc", listOf("arc" to "Arc", "ring" to "Ring", "digital" to "Digital number", "analog" to "Analog needle"))
        action(col, "Customize: colours, wallpapers, dials, corners") { startActivity(Intent(this, CustomizeActivity::class.java)) }
        option(col, "Wallpaper", "wall", "off", listOf("off" to "Off", "glow" to "Accent glow", "art" to "Album art (blurred)", "photo" to "My photo", "map" to "Live map (internet)") + LiveWallView.ids.indices.map { LiveWallView.ids[it] to ("Live: " + LiveWallView.names[it]) }, true)
        option(col, "Wallpaper on every screen", "wall_all", "off", listOf("off" to "Home only", "on" to "All screens"), true)
        action(col, "Choose wallpaper photo") {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "image/*"
            try { startActivityForResult(i, 77) } catch (e: Exception) { toast("No photo picker on this phone") }
        }
        action(col, "Set odometer  (now " + Stats.odometerKm(this) + " km)") {
            val et = android.widget.EditText(this)
            et.inputType = android.text.InputType.TYPE_CLASS_NUMBER
            et.setText(Stats.odometerKm(this).toString())
            android.app.AlertDialog.Builder(this).setTitle("Odometer (km)").setView(et)
                .setPositiveButton("Save") { _, _ ->
                    val v = et.text.toString().toIntOrNull()
                    if (v != null) { Stats.setOdometer(this, v); toast("Odometer set to $v km") }
                }.setNegativeButton("Cancel", null).show()
        }
        action(col, "Customize home screen widgets") { startActivity(Intent(this, WidgetEditActivity::class.java)) }
        option(col, "Speed alert (turns red)", "speed_alert", "0", listOf("0" to "Off", "60" to "60", "80" to "80", "100" to "100", "120" to "120", "140" to "140"))
        option(col, "Auto-start Android Auto", "aa_autostart", "on", listOf("on" to "On", "off" to "Off"))
        option(col, "Android Auto text and icon size (applies next time it connects)", "aa_dpi", "200", listOf("0" to "Auto", "170" to "Bigger", "200" to "Large", "230" to "Extra large", "260" to "Huge"))
        option(col, "Keep Android Auto video playing when covered (for YouTube in Android Auto)", "aa_keepvideo", "on", listOf("on" to "On", "off" to "Off"))
        option(col, "Android Auto over USB cable (keep Off when the USB port goes to the car)", "hu_usb", "off", listOf("off" to "Off", "on" to "On"))
        option(col, "Map on home screen", "map_app", "builtin", listOf("builtin" to "Built-in map", "waze" to "Waze", "google" to "Google Maps", "auto" to "Android Auto / CarPlay"))
        option(col, "Android Auto picture inside the widget", "hu_embed", "on", listOf("on" to "On", "off" to "Full screen"))
        option(col, "Built-in map tiles", "map_tiles", "auto", listOf("auto" to "Auto", "osm" to "OpenStreetMap", "esri" to "Esri street", "dark" to "Esri dark"))
        option(col, "Home screen style", "home_style", "auto", listOf("auto" to "Android Auto style", "widgets" to "Widgets"))
        option(col, "Floating app bar over other apps", "overlay_bar", "off", listOf("off" to "Off", "on" to "On"))
        option(col, "Video: pause while driving", "video_lock", "on", listOf("on" to "On", "off" to "Off"))
        action(col, "Allow \"display over other apps\"" + (if (OverlayService.canDraw(this)) "  \u2713" else "")) { OverlayService.askPermission(this) }
        option(col, "Phone link (Car Home Link app)", "link_on", "on", listOf("on" to "On", "off" to "Off"))
        action(col, "Phone hotspot address (leave empty = automatic)") {
            val et = android.widget.EditText(this)
            et.setText(Prefs.get(this).getString("link_ip", ""))
            android.app.AlertDialog.Builder(this).setTitle("Phone address, e.g. 192.168.43.1").setView(et)
                .setPositiveButton("Save") { _, _ -> Prefs.get(this).edit().putString("link_ip", et.text.toString().trim()).apply() }
                .setNegativeButton("Cancel", null).show()
        }
        option(col, "Show phone notifications on screen", "link_banner", "on", listOf("on" to "On", "off" to "Off"))
        option(col, "Voice directions in Map", "nav_voice", "on", listOf("on" to "On", "off" to "Off"))
        option(col, "Open Headunit Reloaded when the car starts", "auto_hr_s", "on", listOf("on" to "On", "off" to "Off"))
        option(col, "Close Car Home when the car turns off", "close_off_s", "on", listOf("on" to "On", "off" to "Off"))
        action(col, "Make Car Home the default home screen") {
            safeStart(Intent(Settings.ACTION_HOME_SETTINGS), "Open Settings > Apps > Default apps > Home app yourself")
        }
        option(col, "Speed unit", "units", "kmh", listOf("kmh" to "km/h", "mph" to "mph"))
        option(col, "Speedometer top speed", "gauge_max_s", "240", listOf("160" to "160", "200" to "200", "240" to "240", "300" to "300"))
        option(col, "Keep screen on while open", "keep_on_s", "on", listOf("on" to "On", "off" to "Off"))
        action(col, "Show song titles on the Music screen (notification access)") {
            safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        action(col, "Forget the saved OBD2 adapter") {
            Prefs.get(this).edit().remove("obd_addr").apply()
            Obd.disconnect()
            toast("Adapter forgotten")
        }
        sv.addView(col)
        return sv
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 77 && resultCode == RESULT_OK && data?.data != null) {
            if (Wall.savePhoto(this, data.data!!)) {
                Prefs.get(this).edit().putString("wall", "photo").apply()
                Wall.invalidate()
                toast("Wallpaper set")
                recreate()
            } else toast("Could not use that photo")
        }
    }

    override fun onPause() {
        OverlayService.sync(this)
        // gauge_max and keep_on are stored as numbers/booleans elsewhere; mirror the text options here
        val p = Prefs.get(this)
        p.edit()
            .putInt("gauge_max", (p.getString("gauge_max_s", "240") ?: "240").toIntOrNull() ?: 240)
            .putBoolean("keep_on", p.getString("keep_on_s", "on") != "off")
            .putBoolean("auto_hr", p.getString("auto_hr_s", "on") != "off")
            .putBoolean("close_off", p.getString("close_off_s", "on") != "off")
            .apply()
        super.onPause()
    }
}
