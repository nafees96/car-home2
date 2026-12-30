package com.nafees.carhome

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.min

/** Crisp, consistent control icons drawn in code (no emoji, so they look the same everywhere). */
class IconView(ctx: Context, var kind: String, var color: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun set(kind: String) { if (this.kind != kind) { this.kind = kind; invalidate() } }

    private fun tri(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        path.reset(); path.moveTo(x1, y1); path.lineTo(x2, y2); path.lineTo(x3, y3); path.close(); c.drawPath(path, p)
    }

    override fun onDraw(c: Canvas) {
        val s = min(width, height).toFloat() * 0.52f
        val cx = width / 2f
        val cy = height / 2f
        val l = cx - s / 2f
        val r = cx + s / 2f
        val t = cy - s / 2f
        val b = cy + s / 2f
        p.color = color
        p.style = Paint.Style.FILL
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        val sw = s * 0.12f
        when (kind) {
            "play" -> tri(c, l + s * 0.12f, t, l + s * 0.12f, b, r, cy)
            "pause" -> {
                c.drawRoundRect(RectF(l + s * 0.1f, t, l + s * 0.4f, b), s * 0.06f, s * 0.06f, p)
                c.drawRoundRect(RectF(r - s * 0.4f, t, r - s * 0.1f, b), s * 0.06f, s * 0.06f, p)
            }
            "next" -> {
                tri(c, l, t, l, b, cx + s * 0.05f, cy)
                tri(c, cx - s * 0.05f, t, cx - s * 0.05f, b, r - s * 0.12f, cy)
                c.drawRoundRect(RectF(r - s * 0.12f, t, r, b), s * 0.04f, s * 0.04f, p)
            }
            "prev" -> {
                tri(c, r, t, r, b, cx - s * 0.05f, cy)
                tri(c, cx + s * 0.05f, t, cx + s * 0.05f, b, l + s * 0.12f, cy)
                c.drawRoundRect(RectF(l, t, l + s * 0.12f, b), s * 0.04f, s * 0.04f, p)
            }
            "vol", "mute" -> {
                path.reset()
                path.moveTo(l, cy - s * 0.2f); path.lineTo(l + s * 0.25f, cy - s * 0.2f); path.lineTo(l + s * 0.55f, t + s * 0.05f)
                path.lineTo(l + s * 0.55f, b - s * 0.05f); path.lineTo(l + s * 0.25f, cy + s * 0.2f); path.lineTo(l, cy + s * 0.2f); path.close()
                c.drawPath(path, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw
                if (kind == "vol") {
                    c.drawArc(RectF(l + s * 0.45f, cy - s * 0.28f, l + s * 0.95f, cy + s * 0.28f), -50f, 100f, false, p)
                    c.drawArc(RectF(l + s * 0.35f, cy - s * 0.48f, l + s * 1.15f, cy + s * 0.48f), -50f, 100f, false, p)
                } else {
                    c.drawLine(l + s * 0.72f, cy - s * 0.2f, r, cy + s * 0.2f, p)
                    c.drawLine(l + s * 0.72f, cy + s * 0.2f, r, cy - s * 0.2f, p)
                }
            }
            "home" -> {
                path.reset()
                path.moveTo(cx, t); path.lineTo(r, cy - s * 0.02f); path.lineTo(r - s * 0.14f, cy - s * 0.02f); path.lineTo(r - s * 0.14f, b)
                path.lineTo(l + s * 0.14f, b); path.lineTo(l + s * 0.14f, cy - s * 0.02f); path.lineTo(l, cy - s * 0.02f); path.close()
                c.drawPath(path, p)
            }
            "menu" -> {
                for (i in -1..1) c.drawRoundRect(RectF(l, cy + i * s * 0.32f - sw / 2f, r, cy + i * s * 0.32f + sw / 2f), sw / 2f, sw / 2f, p)
            }
            "mic" -> {
                c.drawRoundRect(RectF(cx - s * 0.18f, t, cx + s * 0.18f, cy + s * 0.12f), s * 0.18f, s * 0.18f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw
                c.drawArc(RectF(cx - s * 0.34f, cy - s * 0.2f, cx + s * 0.34f, cy + s * 0.34f), 20f, 140f, false, p)
                c.drawLine(cx, cy + s * 0.34f, cx, b, p)
                c.drawLine(cx - s * 0.16f, b, cx + s * 0.16f, b, p)
            }
            "back" -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw * 1.3f
                path.reset(); path.moveTo(cx + s * 0.18f, t + s * 0.05f); path.lineTo(cx - s * 0.2f, cy); path.lineTo(cx + s * 0.18f, b - s * 0.05f)
                c.drawPath(path, p)
            }
            "close" -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw
                c.drawLine(l + s * 0.1f, t + s * 0.1f, r - s * 0.1f, b - s * 0.1f, p)
                c.drawLine(l + s * 0.1f, b - s * 0.1f, r - s * 0.1f, t + s * 0.1f, p)
            }
            "search" -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw
                c.drawCircle(cx - s * 0.08f, cy - s * 0.08f, s * 0.3f, p)
                c.drawLine(cx + s * 0.14f, cy + s * 0.14f, r, b, p)
            }
            "plus" -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw * 1.2f
                c.drawLine(l, cy, r, cy, p); c.drawLine(cx, t, cx, b, p)
            }
            "minus" -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw * 1.2f
                c.drawLine(l, cy, r, cy, p)
            }
            "target" -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = sw
                c.drawCircle(cx, cy, s * 0.32f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(cx, cy, s * 0.14f, p)
                p.style = Paint.Style.STROKE
                c.drawLine(cx, t, cx, t + s * 0.14f, p); c.drawLine(cx, b, cx, b - s * 0.14f, p)
                c.drawLine(l, cy, l + s * 0.14f, cy, p); c.drawLine(r, cy, r - s * 0.14f, cy, p)
            }
            "phone" -> {
                c.drawRoundRect(RectF(cx - s * 0.26f, t, cx + s * 0.26f, b), s * 0.1f, s * 0.1f, p)
                p.color = (color and 0x00FFFFFF) or 0x66000000
                c.drawCircle(cx, b - s * 0.1f, s * 0.04f, p)
            }
        }
    }
}
