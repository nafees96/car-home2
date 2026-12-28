package com.nafees.carhome

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Process

/** Which apps are open right now (as far as Android lets us see), and a way to close them all. */
object Running {
    private val launched = LinkedHashMap<String, Long>()
    private var since = System.currentTimeMillis()
    private var cache: List<String> = emptyList()
    private var cacheAt = 0L

    fun note(pkg: String) { launched[pkg] = System.currentTimeMillis(); cacheAt = 0L }

    fun hasUsageAccess(c: Context): Boolean = try {
        val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { false }

    private fun userApp(c: Context, pkg: String): Boolean {
        if (pkg == c.packageName) return false
        val pm = c.packageManager
        if (pm.getLaunchIntentForPackage(pkg) == null) return false
        return try {
            val f = pm.getApplicationInfo(pkg, 0).flags
            (f and ApplicationInfo.FLAG_SYSTEM) == 0 || (f and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (e: Exception) { false }
    }

    /** Most recently used first. */
    fun list(c: Context): List<String> {
        val now = System.currentTimeMillis()
        if (now - cacheAt < 2500L) return cache
        cacheAt = now
        val seen = LinkedHashMap<String, Long>()
        for ((k, v) in launched) if (v >= since) seen[k] = v
        if (hasUsageAccess(c)) {
            try {
                val um = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val ev = um.queryEvents(maxOf(since, now - 12L * 3600000L), now)
                val e = UsageEvents.Event()
                while (ev.hasNextEvent()) {
                    ev.getNextEvent(e)
                    if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                        val old = seen[e.packageName] ?: 0L
                        if (e.timeStamp > old) seen[e.packageName] = e.timeStamp
                    }
                }
            } catch (x: Exception) { /* no access */ }
        }
        cache = seen.entries.sortedByDescending { it.value }.map { it.key }.filter { userApp(c, it) }.take(8)
        return cache
    }

    /** Ends the background processes of every installed app (Android lets one app do this only for apps that are not in front). */
    fun closeAll(c: Context, includeHeadunit: Boolean): Int {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val q = Intent(Intent.ACTION_MAIN)
        q.addCategory(Intent.CATEGORY_LAUNCHER)
        var n = 0
        for (ri in c.packageManager.queryIntentActivities(q, 0)) {
            val pkg = ri.activityInfo.packageName
            if (!userApp(c, pkg)) continue
            if (pkg == "gb.xxy.hr" && !includeHeadunit) continue
            try { am.killBackgroundProcesses(pkg); n++ } catch (e: Exception) { /* not allowed */ }
        }
        launched.clear()
        since = System.currentTimeMillis()
        cache = emptyList()
        cacheAt = 0L
        return n
    }
}
