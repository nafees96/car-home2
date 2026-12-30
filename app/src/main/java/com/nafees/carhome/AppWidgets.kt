package com.nafees.carhome

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

/** Lets normal Android app widgets (weather, calendar, music...) live on the Car Home dashboard. */
object AW {
    private const val HOST_ID = 1024
    const val REQ_BIND = 41
    const val REQ_CONFIG = 42

    private var host: AppWidgetHost? = null
    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null
    private var pendingDone: ((Int, AppWidgetProviderInfo) -> Unit)? = null

    private fun h(c: Context): AppWidgetHost {
        var x = host
        if (x == null) { x = AppWidgetHost(c.applicationContext, HOST_ID); host = x }
        return x
    }

    fun start(c: Context) { try { h(c).startListening() } catch (e: Exception) { } }
    fun stop(c: Context) { try { h(c).stopListening() } catch (e: Exception) { } }

    fun isAw(id: String) = id.startsWith("aw:")
    fun idOf(id: String) = id.removePrefix("aw:").toIntOrNull() ?: -1

    fun delete(c: Context, id: String) {
        val n = idOf(id)
        if (n >= 0) try { h(c).deleteAppWidgetId(n) } catch (e: Exception) { }
    }

    fun nameOf(c: Context, id: String): String {
        val n = idOf(id)
        val info = try { AppWidgetManager.getInstance(c).getAppWidgetInfo(n) } catch (e: Exception) { null }
        return info?.loadLabel(c.packageManager) ?: "App widget"
    }

    /** Shows the list of every widget installed apps offer. */
    fun pick(a: Activity, done: (Int, AppWidgetProviderInfo) -> Unit) {
        val mgr = AppWidgetManager.getInstance(a)
        val list = try { mgr.installedProviders.sortedBy { it.loadLabel(a.packageManager).lowercase() } } catch (e: Exception) { emptyList() }
        if (list.isEmpty()) {
            AlertDialog.Builder(a).setTitle("No app widgets found").setMessage("None of your installed apps offer a widget.").setPositiveButton("OK", null).show()
            return
        }
        val names = list.map {
            val app = try { a.packageManager.getApplicationLabel(a.packageManager.getApplicationInfo(it.provider.packageName, 0)).toString() } catch (e: Exception) { it.provider.packageName }
            app + "  \u2022  " + it.loadLabel(a.packageManager)
        }.toTypedArray()
        AlertDialog.Builder(a).setTitle("Phone app widgets").setItems(names) { _, i -> bind(a, list[i], done) }.show()
    }

    private fun bind(a: Activity, info: AppWidgetProviderInfo, done: (Int, AppWidgetProviderInfo) -> Unit) {
        val id = h(a).allocateAppWidgetId()
        pendingId = id
        pendingInfo = info
        pendingDone = done
        val ok = try { AppWidgetManager.getInstance(a).bindAppWidgetIdIfAllowed(id, info.provider) } catch (e: Exception) { false }
        if (ok) configure(a, id, info) else {
            val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            try { a.startActivityForResult(i, REQ_BIND) } catch (e: Exception) { cancel(a) }
        }
    }

    private fun configure(a: Activity, id: Int, info: AppWidgetProviderInfo) {
        if (info.configure != null) {
            try {
                h(a).startAppWidgetConfigureActivityForResult(a, id, 0, REQ_CONFIG, null)
                return
            } catch (e: Exception) { /* add without configuring */ }
        }
        finish(id, info)
    }

    private fun finish(id: Int, info: AppWidgetProviderInfo) {
        val cb = pendingDone
        pendingDone = null
        pendingId = -1
        cb?.invoke(id, info)
    }

    private fun cancel(a: Activity) {
        if (pendingId >= 0) try { h(a).deleteAppWidgetId(pendingId) } catch (e: Exception) { }
        pendingId = -1
        pendingDone = null
    }

    /** Call from onActivityResult. Returns true when it was ours. */
    fun result(a: Activity, req: Int, res: Int, data: Intent?): Boolean {
        if (req != REQ_BIND && req != REQ_CONFIG) return false
        val info = pendingInfo
        if (res != Activity.RESULT_OK || info == null || pendingId < 0) { cancel(a); return true }
        if (req == REQ_BIND) configure(a, pendingId, info) else finish(pendingId, info)
        return true
    }

    /** Default grid size (4 x 2 cells) for a provider. */
    fun cells(c: Context, info: AppWidgetProviderInfo): Pair<Int, Int> {
        val d = c.resources.displayMetrics.density
        val wdp = info.minWidth / 1f
        val hdp = info.minHeight / 1f
        val w = Math.ceil((wdp / (200.0))).toInt().coerceIn(1, 4)
        val hh = if (hdp > 140) 2 else 1
        return Pair(if (d > 0) w else 2, hh)
    }

    fun view(a: BaseActivity, pal: Palette, id: String): WView {
        val n = idOf(id)
        val frame = FrameLayout(a)
        val info = try { AppWidgetManager.getInstance(a).getAppWidgetInfo(n) } catch (e: Exception) { null }
        if (info == null) {
            val t = TextView(a)
            t.text = "Widget missing.\nRemove and add it again."
            t.setTextColor(pal.sub)
            t.gravity = android.view.Gravity.CENTER
            frame.addView(t, FrameLayout.LayoutParams(-1, -1))
            return WView(frame) { }
        }
        val hv = h(a).createView(a, n, info)
        hv.setAppWidget(n, info)
        frame.background = a.roundBg(pal.card, 18)
        frame.setPadding(a.dp(4), a.dp(4), a.dp(4), a.dp(4))
        frame.addView(hv, FrameLayout.LayoutParams(-1, -1))
        return WView(frame) { }
    }
}
