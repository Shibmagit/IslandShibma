package com.shibma.island.data

import android.content.Context
import com.shibma.island.core.LyricsData
import com.shibma.island.lyrics.LrcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Lightweight atomic JSON offline cache for lyrics (max 250 entries, LRU-pruned by lastModified).
 * Avoids heavy SQLite/Room overhead while supporting instant offline playback and .lrc/.txt import.
 */
class LyricsCache(context: Context) {

    private val dir = File(context.filesDir, "lyrics_cache").apply { mkdirs() }
    private val maxEntries = 250

    suspend fun get(trackKey: String): LyricsData? = withContext(Dispatchers.IO) {
        val file = fileFor(trackKey)
        if (!file.exists()) return@withContext null
        runCatching {
            val json = JSONObject(file.readText(Charsets.UTF_8))
            file.setLastModified(System.currentTimeMillis())
            val raw = json.optString("rawLrc", "")
            val title = json.optString("title", "")
            val artist = json.optString("artist", "")
            val source = json.optString("source", "Offline Cache")
            LrcParser.parse(raw, trackKey, title, artist, source)
        }.getOrNull()
    }

    suspend fun put(lyrics: LyricsData) = withContext(Dispatchers.IO) {
        if (lyrics.rawLrc.isBlank()) return@withContext
        runCatching {
            val target = fileFor(lyrics.trackKey)
            val tmp = File(dir, "${target.name}.tmp")
            val json = JSONObject().apply {
                put("trackKey", lyrics.trackKey)
                put("title", lyrics.title)
                put("artist", lyrics.artist)
                put("source", lyrics.source)
                put("rawLrc", lyrics.rawLrc)
            }
            tmp.writeText(json.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
            pruneIfNeeded()
        }
    }

    suspend fun count(): Int = withContext(Dispatchers.IO) {
        dir.listFiles { f -> f.extension == "json" }?.size ?: 0
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        dir.listFiles { f -> f.extension == "json" }?.sumOf { it.length() } ?: 0L
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun pruneIfNeeded() {
        val files = dir.listFiles { f -> f.extension == "json" } ?: return
        if (files.size <= maxEntries) return
        files.sortedBy { it.lastModified() }
            .take(files.size - maxEntries)
            .forEach { it.delete() }
    }

    private fun fileFor(trackKey: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(trackKey.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return File(dir, "$hex.json")
    }
}
