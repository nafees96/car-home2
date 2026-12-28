package com.nafees.carhome

import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent

/** A tiny offline-style command interpreter for what the speech recogniser hears. */
object Voice {
    fun handle(a: BaseActivity, raw: String) {
        val t = raw.lowercase().trim()
        a.toast("\u201C$raw\u201D")
        val am = a.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
        when {
            t.startsWith("navigate to ") -> navigate(a, t.removePrefix("navigate to "))
            t.startsWith("take me to ") -> navigate(a, t.removePrefix("take me to "))
            t.startsWith("directions to ") -> navigate(a, t.removePrefix("directions to "))
            t.startsWith("open ") || t.startsWith("launch ") || t.startsWith("start ") -> openApp(a, t.substringAfter(" "))
            t.contains("dashboard") || t.contains("speed") -> a.open(DashboardActivity::class.java)
            t.contains("weather") -> a.open(WeatherActivity::class.java)
            t.contains("car data") || t.contains("obd") || t.contains("diagnos") -> a.open(ObdActivity::class.java)
            t.contains("trip") || t.contains("achievement") -> a.open(TripsActivity::class.java)
            t.contains("service") || t.contains("maintenance") -> a.open(ServiceActivity::class.java)
            t.contains("setting") -> a.open(SettingsActivity::class.java)
            t.contains("apps") -> a.open(AppsActivity::class.java)
            t.contains("phone") || t.contains("dial") -> a.open(PhoneActivity::class.java)
            t.contains("home") -> a.goHome()
            t.contains("android auto") -> openApp(a, "headunit")
            t.contains("pause") || t.contains("stop music") -> a.mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
            t.contains("next") || t.contains("skip") -> a.mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            t.contains("previous") || t.contains("go back") -> a.mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            t.contains("play") || t.contains("music") -> a.mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            t.contains("volume up") || t.contains("louder") -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            t.contains("volume down") || t.contains("quieter") -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            else -> a.toast("I did not understand. Try: open Waze, navigate to home, play, next, weather.")
        }
    }

    private fun openApp(a: BaseActivity, name: String) {
        val pm = a.packageManager
        val q = Intent(Intent.ACTION_MAIN)
        q.addCategory(Intent.CATEGORY_LAUNCHER)
        val hit = pm.queryIntentActivities(q, 0).firstOrNull { it.loadLabel(pm).toString().lowercase().contains(name.trim()) }
        if (hit != null && a.launchPackage(hit.activityInfo.packageName)) return
        a.toast("No app called \u201C$name\u201D")
    }

    private fun navigate(a: BaseActivity, dest: String) {
        val enc = Uri.encode(dest)
        if (a.isInstalled("com.waze")) {
            a.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("waze://?q=$enc&navigate=yes")))
        } else {
            a.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$enc")), "No navigation app installed")
        }
    }
}
