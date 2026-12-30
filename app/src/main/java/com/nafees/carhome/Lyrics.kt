package com.nafees.carhome

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Time-synced lyrics from LRCLIB (free, no account). Needs internet. */
object Lyrics {
    class Line(val t: Long, val s: String)

    @Volatile var lines: List<Line> = emptyList()
    @Volatile var plain: String? = null
    @Volatile var state = 0          // 0 loading, 1 found, 2 none
    @Volatile private var key = ""

    fun request(title: String, artist: String, durMs: Long) {
        val k = "$title|$artist"
        if (k == key) return
        key = k
        state = 0
        lines = emptyList()
        plain = null
        Thread {
            var found: JSONObject? = null
            try {
                val base = "https://lrclib.net/api/"
                var body = get(base + "get?track_name=" + enc(title) + "&artist_name=" + enc(artist) + (if (durMs > 0) "&duration=" + durMs / 1000 else ""))
                if (body != null) found = JSONObject(body)
                if (found == null) {
                    body = get(base + "search?q=" + enc("$title $artist"))
                    if (body != null) {
                        val arr = JSONArray(body)
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            if (o.optString("syncedLyrics").isNotBlank()) { found = o; break }
                            if (found == null && o.optString("plainLyrics").isNotBlank()) found = o
                        }
                    }
                }
            } catch (e: Exception) { /* none */ }
            if (key != k) return@Thread
            val f = found
            if (f == null) { state = 2; return@Thread }
            val synced = f.optString("syncedLyrics")
            if (synced.isNotBlank()) lines = parse(synced)
            val pl = f.optString("plainLyrics")
            if (pl.isNotBlank()) plain = pl
            state = if (lines.isNotEmpty() || plain != null) 1 else 2
        }.start()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(u: String): String? = try {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 7000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "CarHome/1.0 (personal car launcher)")
        if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) { null }

    private fun parse(lrc: String): List<Line> {
        val out = ArrayList<Line>()
        val re = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?](.*)""")
        for (raw in lrc.lines()) {
            val m = re.matchEntire(raw.trim()) ?: continue
            val min = m.groupValues[1].toLong()
            val sec = m.groupValues[2].toLong()
            val frac = m.groupValues[3]
            val ms = if (frac.isEmpty()) 0L else (frac + "00").substring(0, 3).toLong()
            out.add(Line(min * 60000 + sec * 1000 + ms, m.groupValues[4].trim()))
        }
        return out.sortedBy { it.t }
    }

    fun current(posMs: Long): Int {
        val l = lines
        var idx = -1
        for (i in l.indices) { if (l[i].t <= posMs + 150) idx = i else break }
        return idx
    }
}
