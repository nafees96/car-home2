package com.nafees.carhome.radio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Station logos: downloaded once, kept on the phone, and drawn with a coloured placeholder when a station has none. */
object Logos {
    private val mem = LruCache<String, Bitmap>(48)

    fun cached(c: Context, s: St): Bitmap? = mem.get(s.id)

    /** Blocking. Returns the logo, or null when the station has none we can read. */
    fun get(c: Context, s: St): Bitmap? {
        mem.get(s.id)?.let { return it }
        if (!s.logo.startsWith("http")) return null
        try {
            val dir = File(c.cacheDir, "logos"); dir.mkdirs()
            val f = File(dir, Integer.toHexString(s.logo.hashCode()))
            if (!f.exists() || f.length() == 0L) {
                val h = URL(s.logo).openConnection() as HttpURLConnection
                h.connectTimeout = 5000; h.readTimeout = 7000
                h.setRequestProperty("User-Agent", "CapeRadio/1.0")
                h.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o, 8192) } }
                h.disconnect()
            }
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            BitmapFactory.decodeFile(f.path, o)
            if (o.outWidth <= 0) return null
            var sample = 1
            while (o.outWidth / sample > 600) sample *= 2
            val d = BitmapFactory.Options(); d.inSampleSize = sample
            val b = BitmapFactory.decodeFile(f.path, d) ?: return null
            mem.put(s.id, b)
            return b
        } catch (e: Exception) { return null }
    }

    private fun hue(name: String): Int = (Math.abs(name.lowercase().hashCode()) % 360)

    /** A colourful tile for stations without a logo, with the frequency or first letters on it. */
    fun placeholder(s: St, size: Int = 256): Bitmap {
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val h = hue(s.name)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), Color.HSVToColor(floatArrayOf(h.toFloat(), 0.65f, 0.85f)), Color.HSVToColor(floatArrayOf(((h + 50) % 360).toFloat(), 0.8f, 0.45f)), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        val t = Paint(Paint.ANTI_ALIAS_FLAG)
        t.color = Color.WHITE
        t.textAlign = Paint.Align.CENTER
        t.isFakeBoldText = true
        val txt = if (s.freq.isNotEmpty()) s.freq else s.name.split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.substring(0, 1).uppercase() }
        t.textSize = size * (if (txt.length > 3) 0.3f else 0.42f)
        cv.drawText(txt, size / 2f, size / 2f + t.textSize * 0.35f, t)
        return b
    }

    /** A tiny, stretched copy: looks like a soft blur when drawn full screen. */
    fun soft(b: Bitmap): Bitmap = Bitmap.createScaledBitmap(b, 24, (24f * b.height / b.width).toInt().coerceAtLeast(8), true)
}
