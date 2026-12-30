package com.nafees.carhome

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.service.notification.StatusBarNotification

/** Turn-by-turn text that Waze and Google Maps put in their "navigating" notification. Needs notification access. */
object NavNotif {
    class Info(val pkg: String, val title: String, val text: String, val sub: String, val icon: Bitmap?)

    const val WAZE = "com.waze"
    const val GMAPS = "com.google.android.apps.maps"
    private val map = HashMap<String, Info>()

    @Synchronized fun get(pkg: String): Info? = map[pkg]

    @Synchronized fun drop(s: StatusBarNotification) { if (s.packageName == WAZE || s.packageName == GMAPS) map.remove(s.packageName) }

    fun take(c: Context, s: StatusBarNotification) {
        val p = s.packageName
        if (p != WAZE && p != GMAPS) return
        val n = s.notification ?: return
        if (n.flags and Notification.FLAG_ONGOING_EVENT == 0) return
        val e = n.extras ?: return
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        val sub = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""
        if (title.isBlank() && text.isBlank()) return
        var bmp: Bitmap? = null
        try {
            val d = n.getLargeIcon()?.loadDrawable(c)
            if (d != null) {
                val w = if (d.intrinsicWidth > 0) d.intrinsicWidth else 96
                val h = if (d.intrinsicHeight > 0) d.intrinsicHeight else 96
                bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val cv = Canvas(bmp)
                d.setBounds(0, 0, w, h)
                d.draw(cv)
            }
        } catch (ex: Exception) { }
        synchronized(this) { map[p] = Info(p, title, text, sub, bmp) }
    }
}
