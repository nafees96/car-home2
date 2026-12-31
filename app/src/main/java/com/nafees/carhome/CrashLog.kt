package com.nafees.carhome

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.ScrollView
import android.widget.TextView

/** Remembers the last crash so it can be shown (and copied) the next time the app opens. */
object CrashLog {
    fun install(c: Context) {
        val app = c.applicationContext
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                val txt = "Thread: ${t.name}\nTime: ${java.util.Date()}\n\n$sw"
                Prefs.get(app).edit().putString("last_crash", txt.take(12000)).commit()
            } catch (x: Throwable) { }
            old?.uncaughtException(t, e)
        }
    }

    /** Shows the last crash once, with a Copy button. */
    fun showIfAny(a: Activity) {
        val p = Prefs.get(a)
        val txt = p.getString("last_crash", null) ?: return
        p.edit().remove("last_crash").apply()
        val tv = TextView(a)
        tv.text = txt
        tv.textSize = 11f
        tv.setTextIsSelectable(true)
        tv.setPadding(32, 16, 32, 16)
        val sv = ScrollView(a)
        sv.addView(tv)
        AlertDialog.Builder(a).setTitle("Car Home crashed last time").setView(sv)
            .setPositiveButton("Copy") { _, _ ->
                (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", txt))
            }
            .setNegativeButton("Close", null).show()
    }
}
