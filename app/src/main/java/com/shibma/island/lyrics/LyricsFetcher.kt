package com.shibma.island.lyrics

import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.LyricsData
import com.shibma.island.data.LyricsCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

/**
 * Multi-source synced lyrics fetcher using lightweight HttpURLConnection (zero bloated HTTP deps).
 * - Checks local offline cache first.
 * - Strictly honors [offlineOnly] toggle (zero network calls when enabled).
 * - Primary: LRCLIB (/api/get + /api/search).
 * - Optional parallel fallbacks: NetEase & KuGou public endpoints.
 * - Caches winning hit locally for offline replay & battery savings.
 */
class LyricsFetcher(private val cache: LyricsCache) {

    private val userAgent = "ShibmaIsland/0.1.0 (https://github.com/Shibmagit/IslandShibma)"

    suspend fun fetch(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        offlineOnly: Boolean,
        allowFallbacks: Boolean
    ): LyricsData? = withContext(Dispatchers.IO) {
        val trackKey = TrackMatcher.buildTrackKey(title, artist)
        if (trackKey == "|") return@withContext null

        // 1) Local offline cache always comes first
        cache.get(trackKey)?.let { cached ->
            DiagnosticsLog.log("Lyrics", "Cache hit for '$title' (${cached.source})")
            return@withContext cached
        }

        if (offlineOnly) {
            DiagnosticsLog.log("Lyrics", "Offline-only active; skipped network for '$title'")
            return@withContext null
        }

        val cleanTitle = TrackMatcher.cleanTitle(title)
        val cleanArtist = TrackMatcher.cleanArtist(artist)

        val result = withTimeoutOrNull(8_500L) {
            coroutineScope {
                val lrclibDeferred = async {
                    fetchFromLrclib(trackKey, cleanTitle, cleanArtist, album, durationMs)
                }
                val neteaseDeferred = if (allowFallbacks) {
                    async { fetchFromNetEase(trackKey, cleanTitle, cleanArtist, durationMs) }
                } else null
                val kugouDeferred = if (allowFallbacks) {
                    async { fetchFromKuGou(trackKey, cleanTitle, cleanArtist, durationMs) }
                } else null

                val primary = lrclibDeferred.await()
                if (primary != null && primary.isSynced) {
                    neteaseDeferred?.cancel()
                    kugouDeferred?.cancel()
                    return@coroutineScope primary
                }

                val candidates = listOfNotNull(
                    primary,
                    neteaseDeferred?.await(),
                    kugouDeferred?.await()
                )
                candidates.firstOrNull { it.isSynced } ?: candidates.firstOrNull()
            }
        }

        if (result != null) {
            cache.put(result)
            DiagnosticsLog.log(
                "Lyrics",
                "Fetched '${title}' from ${result.source} (synced=${result.isSynced}, lines=${result.lines.size})"
            )
        } else {
            DiagnosticsLog.log("Lyrics", "No lyrics found for '$title'")
        }
        result
    }

    private fun fetchFromLrclib(
        trackKey: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long
    ): LyricsData? = runCatching {
        val tEnc = enc(title)
        val aEnc = enc(artist)
        val durSec = if (durationMs > 0L) (durationMs / 1000L) else 0L

        // Exact GET first
        val getUrl = buildString {
            append("https://lrclib.net/api/get?track_name=").append(tEnc)
            if (artist.isNotBlank()) append("&artist_name=").append(aEnc)
            if (album.isNotBlank()) append("&album_name=").append(enc(album))
            if (durSec > 0L) append("&duration=").append(durSec)
        }
        val exactBody = httpGet(getUrl)
        if (exactBody != null) {
            val obj = JSONObject(exactBody)
            val synced = obj.optString("syncedLyrics", "")
            val plain = obj.optString("plainLyrics", "")
            if (synced.isNotBlank()) {
                return@runCatching LrcParser.parse(synced, trackKey, title, artist, "LRCLIB")
            }
            if (plain.isNotBlank()) {
                return@runCatching LrcParser.parse(plain, trackKey, title, artist, "LRCLIB (plain)")
            }
        }

        // Fuzzy search fallback
        val q = enc("$title $artist".trim())
        val searchBody = httpGet("https://lrclib.net/api/search?q=$q") ?: return@runCatching null
        val arr = JSONArray(searchBody)
        var bestScore = 0.62
        var bestObj: JSONObject? = null
        for (i in 0 until minOf(arr.length(), 10)) {
            val item = arr.optJSONObject(i) ?: continue
            val hasSynced = item.optString("syncedLyrics", "").isNotBlank()
            val hasPlain = item.optString("plainLyrics", "").isNotBlank()
            if (!hasSynced && !hasPlain) continue
            val score = TrackMatcher.scoreMatch(
                queryTitle = title,
                queryArtist = artist,
                queryDurationMs = durationMs,
                candidateTitle = item.optString("trackName", ""),
                candidateArtist = item.optString("artistName", ""),
                candidateDurationSec = item.optDouble("duration", -1.0).takeIf { it > 0 }
            ) + if (hasSynced) 0.08 else 0.0
            if (score > bestScore) {
                bestScore = score
                bestObj = item
            }
        }
        bestObj?.let { obj ->
            val synced = obj.optString("syncedLyrics", "")
            val plain = obj.optString("plainLyrics", "")
            if (synced.isNotBlank()) LrcParser.parse(synced, trackKey, title, artist, "LRCLIB")
            else LrcParser.parse(plain, trackKey, title, artist, "LRCLIB (plain)")
        }
    }.getOrNull()

    private fun fetchFromNetEase(
        trackKey: String,
        title: String,
        artist: String,
        durationMs: Long
    ): LyricsData? = runCatching {
        val q = enc("$title $artist".trim())
        val searchBody = httpGet(
            "https://music.163.com/api/search/get/web?csrf_token=&type=1&limit=5&s=$q"
        ) ?: return@runCatching null
        val songs = JSONObject(searchBody)
            .optJSONObject("result")
            ?.optJSONArray("songs") ?: return@runCatching null

        var bestScore = 0.66
        var bestId = -1L
        for (i in 0 until minOf(songs.length(), 5)) {
            val song = songs.optJSONObject(i) ?: continue
            val candTitle = song.optString("name", "")
            val candArtist = song.optJSONArray("artists")?.optJSONObject(0)?.optString("name", "") ?: ""
            val candDurSec = song.optLong("duration", 0L) / 1000.0
            val score = TrackMatcher.scoreMatch(title, artist, durationMs, candTitle, candArtist, candDurSec)
            if (score > bestScore) {
                bestScore = score
                bestId = song.optLong("id", -1L)
            }
        }
        if (bestId <= 0L) return@runCatching null

        val lyrBody = httpGet("https://music.163.com/api/song/lyric?id=$bestId&lv=1&tv=-1")
            ?: return@runCatching null
        val lrc = JSONObject(lyrBody).optJSONObject("lrc")?.optString("lyric", "").orEmpty()
        if (lrc.isBlank()) return@runCatching null
        val parsed = LrcParser.parse(lrc, trackKey, title, artist, "NetEase")
        parsed.takeIf { it.lines.isNotEmpty() }
    }.getOrNull()

    private fun fetchFromKuGou(
        trackKey: String,
        title: String,
        artist: String,
        durationMs: Long
    ): LyricsData? = runCatching {
        val keyword = enc("$artist $title".trim())
        val durParam = if (durationMs > 0L) "&duration=$durationMs" else ""
        val searchBody = httpGet(
            "https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=$keyword$durParam"
        ) ?: return@runCatching null
        val candidates = JSONObject(searchBody).optJSONArray("candidates") ?: return@runCatching null
        if (candidates.length() == 0) return@runCatching null

        var bestScore = 0.65
        var bestId = ""
        var bestAccessKey = ""
        for (i in 0 until minOf(candidates.length(), 5)) {
            val c = candidates.optJSONObject(i) ?: continue
            val score = TrackMatcher.scoreMatch(
                title, artist, durationMs,
                c.optString("song", ""),
                c.optString("singer", ""),
                c.optLong("duration", 0L) / 1000.0
            )
            if (score > bestScore) {
                bestScore = score
                bestId = c.optString("id", "")
                bestAccessKey = c.optString("accesskey", "")
            }
        }
        if (bestId.isBlank() || bestAccessKey.isBlank()) return@runCatching null

        val dlBody = httpGet(
            "https://lyrics.kugou.com/download?ver=1&client=pc&id=$bestId&accesskey=$bestAccessKey&fmt=lrc&charset=utf8"
        ) ?: return@runCatching null
        val encoded = JSONObject(dlBody).optString("content", "")
        if (encoded.isBlank()) return@runCatching null
        val decoded = String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
        val parsed = LrcParser.parse(decoded, trackKey, title, artist, "KuGou")
        parsed.takeIf { it.lines.isNotEmpty() }
    }.getOrNull()

    private fun httpGet(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_500
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
