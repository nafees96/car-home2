package com.nafees.carhome.radio

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A radio station. [url] can be empty for the presets; the stream is then looked up by [name]. */
class St(val id: String, val name: String, val url: String, val freq: String, val logo: String = "")

class Hit(val url: String, val logo: String)

object Stations {
    private const val PREF = "cape_radio"
    private val hosts = listOf("de1", "nl1", "at1", "fi1")

    /** The two stations that are always there, first in the list. */
    val presets = listOf(
        St("voice of the cape", "Voice of the Cape", "", "91.3"),
        St("kfm 94.5", "Kfm", "", "94.5")
    )

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun load(c: Context): List<St> {
        val out = ArrayList<St>()
        try {
            val a = JSONArray(prefs(c).getString("list", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(St(o.getString("i"), o.getString("n"), o.optString("u"), o.optString("f"), o.optString("l")))
            }
        } catch (e: Exception) { /* start again from the presets */ }
        if (out.isEmpty()) return presets
        return out
    }

    private fun save(c: Context, l: List<St>) {
        val a = JSONArray()
        for (s in l) a.put(JSONObject().put("i", s.id).put("n", s.name).put("u", s.url).put("f", s.freq).put("l", s.logo))
        prefs(c).edit().putString("list", a.toString()).apply()
    }

    fun favourites(c: Context): Set<String> = prefs(c).getStringSet("fav", emptySet()) ?: emptySet()

    fun isFav(c: Context, id: String) = id in favourites(c)

    fun toggleFav(c: Context, id: String): Boolean {
        val s = favourites(c).toMutableSet()
        val on = if (id in s) { s.remove(id); false } else { s.add(id); true }
        prefs(c).edit().putStringSet("fav", s).apply()
        return on
    }

    fun find(c: Context, id: String): St? = load(c).firstOrNull { it.id == id }

    private fun get(path: String): JSONArray? {
        for (h in hosts) {
            try {
                val u = URL("https://$h.api.radio-browser.info/json/$path")
                val con = u.openConnection() as HttpURLConnection
                con.connectTimeout = 5000; con.readTimeout = 9000
                con.setRequestProperty("User-Agent", "CapeRadio/1.0")
                val t = con.inputStream.bufferedReader().readText()
                con.disconnect()
                return JSONArray(t)
            } catch (e: Exception) { /* next server */ }
        }
        return null
    }

    private fun freqOf(name: String): String = Regex("(8[7-9]|9\\d|10[0-8])\\.\\d").find(name)?.value ?: ""

    /** Finds the live stream for one station by name (South Africa only), preferring the one that carries [freq] in its name. */
    fun lookup(name: String, freq: String): Hit? {
        val a = get("stations/search?name=${Uri.encode(name)}&country=South%20Africa&hidebroken=true&order=clickcount&reverse=true&limit=25") ?: return null
        var best: Hit? = null
        val q = name.lowercase()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val nm = o.optString("name").lowercase()
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }
            if (!url.startsWith("http") || o.optInt("lastcheckok", 1) != 1 || !nm.contains(q.substringBefore(' ').ifBlank { q })) continue
            val hit = Hit(url, o.optString("favicon"))
            if (freq.isNotEmpty() && nm.contains(freq)) return hit
            if (best == null) best = hit
        }
        return best
    }

    /** Downloads every Western Cape station it can find and keeps the list on the phone for good. Returns how many it has. */
    fun refresh(c: Context): Int {
        val found = LinkedHashMap<String, St>()
        fun add(o: JSONObject) {
            val nm = o.optString("name").trim()
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }
            if (nm.isEmpty() || !url.startsWith("http") || o.optInt("lastcheckok", 1) != 1) return
            val id = nm.lowercase()
            if (found.values.any { it.url == url }) return
            if (!found.containsKey(id)) found[id] = St(id, nm, url, freqOf(nm), o.optString("favicon"))
        }
        val byState = get("stations/search?country=South%20Africa&state=Western%20Cape&hidebroken=true&order=name&limit=500")
        if (byState != null) for (i in 0 until byState.length()) add(byState.getJSONObject(i))
        for (q in listOf("cape", "kfm", "good hope", "bush radio", "smile 90.4", "fine music", "helderberg", "tygerberg", "heart 104.9", "radio atlantis", "umhlobo", "classic", "bokradio", "rsg cape")) {
            val a = get("stations/search?name=${Uri.encode(q)}&country=South%20Africa&hidebroken=true&order=clickcount&reverse=true&limit=15") ?: continue
            for (i in 0 until a.length()) add(a.getJSONObject(i))
        }
        if (found.isEmpty()) return load(c).size
        val old = load(c)
        val out = ArrayList<St>(presets)
        // keep the stream already found for a preset so it keeps working offline
        for ((i, p) in presets.withIndex()) {
            val was = old.firstOrNull { it.id == p.id }
            val hit = if (was != null && was.url.isNotBlank() && was.logo.isNotBlank()) Hit(was.url, was.logo) else lookup(p.name, p.freq)
            if (hit != null) out[i] = St(p.id, p.name, hit.url.ifBlank { was?.url ?: "" }, p.freq, hit.logo.ifBlank { was?.logo ?: "" })
        }
        for (s in found.values) {
            if (out.any { it.id == s.id || (s.url.isNotEmpty() && it.url == s.url) }) continue
            if (s.id.contains("kfm") && s.freq == "94.5") continue
            out.add(s)
        }
        // stations added by hand are never dropped
        for (s in old) if (out.none { it.id == s.id }) out.add(s)
        save(c, out)
        return out.size
    }

    fun addOwn(c: Context, name: String, url: String) {
        val l = load(c).toMutableList()
        l.add(St(name.lowercase(), name, url, freqOf(name)))
        save(c, l)
    }

    /** Makes sure the presets have a working stream saved. */
    fun ensurePresets(c: Context) {
        val l = load(c).toMutableList()
        var changed = false
        for ((i, s) in l.withIndex()) {
            if ((s.url.isBlank() || s.logo.isBlank()) && presets.any { it.id == s.id }) {
                val h = lookup(s.name, s.freq)
                if (h != null) { l[i] = St(s.id, s.name, s.url.ifBlank { h.url }, s.freq, s.logo.ifBlank { h.logo }); changed = true }
            }
        }
        if (changed) save(c, l)
    }
}
