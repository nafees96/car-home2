package com.nafees.carhome

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

object Prefs {
    fun get(c: Context): SharedPreferences = c.getSharedPreferences("carhome", Context.MODE_PRIVATE)
}

class Palette(val bg: Int, val card: Int, val text: Int, val sub: Int, val accent: Int)

object Theme {
    /** mode: auto (night after 18:00 and before 06:00), day, night, amoled */
    fun palette(ctx: Context): Palette {
        val mode = Prefs.get(ctx).getString("theme", "auto") ?: "auto"
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val night = when (mode) {
            "day" -> false
            "night", "amoled" -> true
            else -> hour < 6 || hour >= 18
        }
        return when {
            mode == "amoled" -> Palette(0xFF000000.toInt(), 0xFF121212.toInt(), 0xFFFFFFFF.toInt(), 0xFF9AA0A6.toInt(), 0xFF4FC3F7.toInt())
            night -> Palette(0xFF10151C.toInt(), 0xFF1C2430.toInt(), 0xFFEAEFF5.toInt(), 0xFF8FA0B3.toInt(), 0xFF4FC3F7.toInt())
            else -> Palette(0xFFF1F4F8.toInt(), 0xFFFFFFFF.toInt(), 0xFF16202B.toInt(), 0xFF5B6B7C.toInt(), 0xFF0B79D0.toInt())
        }
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.roundBg(color: Int, radiusDp: Int): GradientDrawable {
    val d = GradientDrawable()
    d.setColor(color)
    d.cornerRadius = dp(radiusDp).toFloat()
    return d
}

/** Rounded background that changes colour while pressed, so a tap gives instant feedback. */
fun Context.pressable(normal: Int, pressed: Int, radiusDp: Int): StateListDrawable {
    val s = StateListDrawable()
    s.addState(intArrayOf(android.R.attr.state_pressed), roundBg(pressed, radiusDp))
    s.addState(intArrayOf(), roundBg(normal, radiusDp))
    return s
}

fun Context.label(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sizeSp
    t.setTextColor(color)
    if (bold) t.typeface = Typeface.DEFAULT_BOLD
    return t
}

fun Context.tile(pal: Palette, icon: String, title: String, sub: String = "", onClick: () -> Unit): View {
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    box.gravity = Gravity.CENTER
    box.background = pressable(pal.card, pal.accent, 16)
    box.setPadding(dp(6), dp(6), dp(6), dp(6))
    box.isClickable = true
    box.setOnClickListener { onClick() }
    val ic = label(icon, 32f, pal.text)
    ic.gravity = Gravity.CENTER
    box.addView(ic)
    val tt = label(title, 17f, pal.text, true)
    tt.gravity = Gravity.CENTER
    box.addView(tt)
    if (sub.isNotEmpty()) {
        val ss = label(sub, 12f, pal.sub)
        ss.gravity = Gravity.CENTER
        box.addView(ss)
    }
    return box
}

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun Context.launchPackage(pkg: String): Boolean {
    val i = packageManager.getLaunchIntentForPackage(pkg) ?: return false
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try { startActivity(i); true } catch (e: Exception) { false }
}

fun Context.isInstalled(pkg: String): Boolean = packageManager.getLaunchIntentForPackage(pkg) != null

fun Context.safeStart(i: Intent, failMsg: String = "Nothing on this phone can open that") {
    try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    } catch (e: ActivityNotFoundException) {
        toast(failMsg)
    } catch (e: Exception) {
        toast(failMsg)
    }
}

fun Context.mediaKey(code: Int) {
    val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

object Pins {
    private val defaults = listOf("gb.xxy.hr", "com.waze", "com.google.android.apps.maps")

    fun list(c: Context): List<String> {
        val raw = Prefs.get(c).getString("pins", null) ?: return defaults.filter { c.isInstalled(it) }
        return raw.split(",").filter { it.isNotEmpty() }
    }

    fun toggle(c: Context, pkg: String): Boolean {
        val cur = list(c).toMutableList()
        val nowPinned = if (cur.contains(pkg)) { cur.remove(pkg); false } else { cur.add(pkg); true }
        Prefs.get(c).edit().putString("pins", cur.joinToString(",")).apply()
        return nowPinned
    }
}

/** Every screen: landscape, full screen, themed, optional back header. Subclasses build their content in buildContent(). */
abstract class BaseActivity : Activity() {
    protected lateinit var pal: Palette
    protected val ui = Handler(Looper.getMainLooper())
    private var palBg = 0

    open val screenTitle: String = ""
    open val showBack: Boolean = true

    abstract fun buildContent(): View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        pal = Theme.palette(this)
        palBg = pal.bg
        if (Prefs.get(this).getBoolean("keep_on", true)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        setContentView(buildRoot())
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    override fun onResume() {
        super.onResume()
        hideSystemUi()
        if (Theme.palette(this).bg != palBg) recreate()   // day/night switched while the app was open
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onPause() {
        ui.removeCallbacksAndMessages(null)
        super.onPause()
    }

    private fun buildRoot(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(pal.bg)
        if (showBack) root.addView(buildHeader(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)))
        root.addView(buildContent(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun buildHeader(): View {
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(8), dp(6), dp(8), dp(6))
        val back = label("\u2039  Home", 18f, pal.text, true)
        back.gravity = Gravity.CENTER
        back.background = pressable(pal.card, pal.accent, 12)
        back.setPadding(dp(18), 0, dp(18), 0)
        back.setOnClickListener { finish() }
        bar.addView(back, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        val t = label(screenTitle, 22f, pal.text, true)
        t.setPadding(dp(16), 0, 0, 0)
        bar.addView(t)
        return bar
    }

    protected fun weighted(v: View, w: Float = 1f, m: Int = 4): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, w)
        lp.setMargins(dp(m), dp(m), dp(m), dp(m))
        return lp
    }
}
