package com.nafees.carhome

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import android.view.View
import java.util.Calendar
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** This phone's own battery (the Mate), for the top of the screens. */
object Battery {
    private fun sticky(c: Context): Intent? = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    fun percent(c: Context): Int {
        val i = sticky(c) ?: return -1
        val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (l < 0 || s <= 0) -1 else l * 100 / s
    }
    fun charging(c: Context): Boolean {
        val st = sticky(c)?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
    }
    fun text(c: Context): String {
        val p = percent(c)
        if (p < 0) return ""
        return (if (charging(c)) "\u26A1 " else "\uD83D\uDD0B ") + p + "%"
    }
}

private fun withAlpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a shl 24)

private fun shiftHue(c: Int, deg: Float): Int {
    val hsv = FloatArray(3)
    Color.colorToHSV(c, hsv)
    hsv[0] = (hsv[0] + deg + 360f) % 360f
    return Color.HSVToColor(hsv)
}

/** Animated wallpapers drawn in code. The stars and the road speed up with the car. */
class LiveWallView(ctx: Context, private val style: String, private val accent: Int, private val bgc: Int, private val animate: Boolean) : View(ctx) {
    companion object {
        val ids = listOf("aurora", "stars", "road", "rain", "waves", "embers")
        val names = listOf("Aurora", "Starfield (speeds up)", "Synthwave road", "Rain", "Waves", "Embers")
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rnd = Random(7)
    private val n = 90
    private val px = FloatArray(n) { rnd.nextFloat() * 2f - 1f }
    private val py = FloatArray(n) { rnd.nextFloat() * 2f - 1f }
    private val pz = FloatArray(n) { 0.05f + rnd.nextFloat() }
    private var last = System.nanoTime()
    private var t = 0f
    private var phase = 0f
    private val path = Path()

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
        last = now
        if (animate) t += dt
        val w = width.toFloat()
        val h = height.toFloat()
        val kmh = Trip.shownKmh()
        c.drawColor(bgc)
        when (style) {
            "aurora" -> aurora(c, w, h)
            "stars" -> stars(c, w, h, dt, kmh)
            "road" -> road(c, w, h, dt, kmh)
            "rain" -> rain(c, w, h, dt)
            "waves" -> waves(c, w, h)
            "embers" -> embers(c, w, h, dt)
        }
        if (animate) postInvalidateDelayed(38)
    }

    private fun aurora(c: Canvas, w: Float, h: Float) {
        val r = max(w, h) * 0.6f
        for (i in 0 until 3) {
            val cx = w * (0.5f + 0.45f * sin(t * 0.18f + i * 2.1f))
            val cy = h * (0.5f + 0.38f * cos(t * 0.13f + i * 1.7f))
            val col = shiftHue(accent, i * 55f)
            p.shader = RadialGradient(cx, cy, r, withAlpha(col, 0x80), withAlpha(col, 0), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p)
        }
        p.shader = null
    }

    private fun stars(c: Canvas, w: Float, h: Float, dt: Float, kmh: Float) {
        val speed = 0.12f + kmh * 0.012f
        p.style = Paint.Style.STROKE
        for (i in 0 until n) {
            val oldZ = pz[i]
            pz[i] -= speed * dt * 0.5f
            if (!animate) pz[i] = oldZ
            if (pz[i] <= 0.03f) {
                px[i] = rnd.nextFloat() * 2f - 1f; py[i] = rnd.nextFloat() * 2f - 1f; pz[i] = 1f
                continue
            }
            val sx = w / 2f + px[i] / pz[i] * w * 0.35f
            val sy = h / 2f + py[i] / pz[i] * h * 0.35f
            val ox = w / 2f + px[i] / (pz[i] + speed * 0.08f) * w * 0.35f
            val oy = h / 2f + py[i] / (pz[i] + speed * 0.08f) * h * 0.35f
            val a = ((1f - pz[i]) * 255f).toInt().coerceIn(30, 255)
            p.color = withAlpha(if (i % 7 == 0) accent else Color.WHITE, a)
            p.strokeWidth = 1f + (1f - pz[i]) * 3f
            c.drawLine(ox, oy, sx, sy, p)
        }
        p.style = Paint.Style.FILL
    }

    private fun road(c: Canvas, w: Float, h: Float, dt: Float, kmh: Float) {
        val hor = h * 0.52f
        p.shader = LinearGradient(0f, 0f, 0f, hor, bgc, withAlpha(accent, 0x70), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, hor, p)
        p.shader = null
        // sun
        p.shader = RadialGradient(w / 2f, hor, h * 0.32f, withAlpha(shiftHue(accent, 40f), 0xCC), withAlpha(accent, 0), Shader.TileMode.CLAMP)
        c.drawCircle(w / 2f, hor, h * 0.32f, p)
        p.shader = null
        // floor and grid
        p.color = withAlpha(bgc, 0xFF)
        c.drawRect(0f, hor, w, h, p)
        if (animate) phase = (phase + dt * (0.25f + kmh / 40f)) % 1f
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = withAlpha(accent, 0xA0)
        for (k in -10..10) c.drawLine(w / 2f, hor, w / 2f + k * w * 0.18f, h, p)
        for (k in 0 until 10) {
            val z = ((k + phase) / 10f)
            val y = hor + (h - hor) * z * z
            c.drawLine(0f, y, w, y, p)
        }
        c.drawLine(0f, hor, w, hor, p)
        p.style = Paint.Style.FILL
    }

    private fun rain(c: Canvas, w: Float, h: Float, dt: Float) {
        p.shader = LinearGradient(0f, 0f, 0f, h, bgc, withAlpha(accent, 0x30), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        for (i in 0 until n) {
            if (animate) py[i] += dt * (0.9f + pz[i] * 1.4f)
            if (py[i] > 1.1f) { py[i] = -1.1f; px[i] = rnd.nextFloat() * 2f - 1f }
            val x = (px[i] * 0.5f + 0.5f) * w
            val y = (py[i] * 0.5f + 0.5f) * h
            p.strokeWidth = 1f + pz[i] * 1.5f
            p.color = withAlpha(accent, (60 + pz[i] * 110).toInt())
            c.drawLine(x, y, x - 4f, y + 14f + pz[i] * 20f, p)
        }
        p.style = Paint.Style.FILL
    }

    private fun waves(c: Canvas, w: Float, h: Float) {
        for (l in 0 until 4) {
            path.reset()
            path.moveTo(0f, h)
            val base = h * (0.55f + l * 0.12f)
            var x = 0f
            while (x <= w + 12f) {
                val y = base + sin(x / w * 6.28f * (1f + l * 0.4f) + t * (0.6f + l * 0.25f)) * h * 0.05f
                path.lineTo(x, y)
                x += 12f
            }
            path.lineTo(w, h)
            path.close()
            p.color = withAlpha(shiftHue(accent, l * 25f), 0x38 + l * 0x14)
            c.drawPath(path, p)
        }
    }

    private fun embers(c: Canvas, w: Float, h: Float, dt: Float) {
        for (i in 0 until n) {
            if (animate) {
                py[i] -= dt * (0.08f + pz[i] * 0.22f)
                px[i] += sin(t + i) * dt * 0.05f
            }
            if (py[i] < -1.1f) { py[i] = 1.1f; px[i] = rnd.nextFloat() * 2f - 1f }
            val x = (px[i] * 0.5f + 0.5f) * w
            val y = (py[i] * 0.5f + 0.5f) * h
            val r = 1.5f + pz[i] * 4f
            val a = (90 + 90 * sin(t * 2f + i)).toInt().coerceIn(20, 200)
            p.shader = RadialGradient(x, y, r * 3f, withAlpha(accent, a), withAlpha(accent, 0), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, r * 3f, p)
        }
        p.shader = null
    }
}

/** Lane view: the road runs toward you as the car goes faster. */
class RoadView(ctx: Context) : View(ctx) {
    var accent = 0
    var line = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var last = System.nanoTime()

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
        last = now
        val kmh = Trip.shownKmh()
        val w = width.toFloat()
        val h = height.toFloat()
        val top = h * 0.12f
        val cx = w / 2f
        phase = (phase + dt * (0.15f + kmh / 50f)) % 1f
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = max(2f, w * 0.012f)
        p.color = line
        c.drawLine(cx - w * 0.06f, top, w * 0.06f, h, p)
        c.drawLine(cx + w * 0.06f, top, w * 0.94f, h, p)
        p.color = withAlpha(accent, 0xE0)
        for (k in 0 until 6) {
            val z0 = (k + phase) / 6f
            val z1 = (k + phase + 0.45f) / 6f
            val y0 = top + (h - top) * z0 * z0
            val y1 = top + (h - top) * min(1f, z1) * min(1f, z1)
            p.strokeWidth = 2f + z0 * w * 0.02f
            c.drawLine(cx, y0, cx, y1, p)
        }
        // the car, seen from behind
        p.style = Paint.Style.FILL
        val cw = w * 0.2f
        val chh = h * 0.2f
        val r = RectF(cx - cw / 2f, h - chh * 1.25f, cx + cw / 2f, h - chh * 0.25f)
        p.color = withAlpha(accent, 0x55)
        c.drawRoundRect(RectF(r.left - 6f, r.top - 6f, r.right + 6f, r.bottom + 6f), 18f, 18f, p)
        p.color = 0xFF111418.toInt()
        c.drawRoundRect(r, 14f, 14f, p)
        p.color = 0xFFFF3B3B.toInt()
        c.drawRoundRect(RectF(r.left + cw * 0.08f, r.centerY(), r.left + cw * 0.3f, r.centerY() + chh * 0.12f), 4f, 4f, p)
        c.drawRoundRect(RectF(r.right - cw * 0.3f, r.centerY(), r.right - cw * 0.08f, r.centerY() + chh * 0.12f), 4f, 4f, p)
        postInvalidateDelayed(40)
    }
}

/** A classic analog clock face with a sweeping second hand. */
class AnalogClockView(ctx: Context) : View(ctx) {
    var ring = 0
    var hand = 0
    var accent = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val r = s / 2f - s * 0.05f
        p.style = Paint.Style.STROKE
        p.strokeWidth = s * 0.02f
        p.color = ring
        c.drawCircle(cx, cy, r, p)
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90.0)
            val l = if (i % 5 == 0) r * 0.12f else r * 0.05f
            p.strokeWidth = if (i % 5 == 0) s * 0.016f else s * 0.007f
            c.drawLine(cx + (r * 0.98f * cos(a)).toFloat(), cy + (r * 0.98f * sin(a)).toFloat(),
                cx + ((r * 0.98f - l) * cos(a)).toFloat(), cy + ((r * 0.98f - l) * sin(a)).toFloat(), p)
        }
        val cal = Calendar.getInstance()
        val ms = cal.get(Calendar.MILLISECOND)
        val sec = cal.get(Calendar.SECOND) + ms / 1000f
        val mn = cal.get(Calendar.MINUTE) + sec / 60f
        val hr = (cal.get(Calendar.HOUR) % 12) + mn / 60f
        fun drawHand(angDeg: Float, len: Float, wd: Float, col: Int) {
            val a = Math.toRadians((angDeg - 90f).toDouble())
            p.strokeWidth = wd
            p.color = col
            p.strokeCap = Paint.Cap.ROUND
            c.drawLine(cx, cy, cx + (r * len * cos(a)).toFloat(), cy + (r * len * sin(a)).toFloat(), p)
        }
        drawHand(hr * 30f, 0.5f, s * 0.035f, hand)
        drawHand(mn * 6f, 0.75f, s * 0.025f, hand)
        drawHand(sec * 6f, 0.85f, s * 0.012f, accent)
        p.style = Paint.Style.FILL
        p.color = accent
        c.drawCircle(cx, cy, s * 0.03f, p)
        postInvalidateDelayed(50)
    }
}
