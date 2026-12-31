package com.shibma.island.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Persists per-song lyrics timing offsets (milliseconds) so users only calibrate once per track.
 */
class PerSongOffsetStore(context: Context) {

    private val file = File(context.filesDir, "lyrics_offsets.json")
    private val lock = Any()
    private var cache: MutableMap<String, Long>? = null

    private fun loadLocked(): MutableMap<String, Long> {
        cache?.let { return it }
        val map = mutableMapOf<String, Long>()
        if (file.exists()) {
            runCatching {
                val json = JSONObject(file.readText(Charsets.UTF_8))
                json.keys().forEach { key ->
                    map[key] = json.optLong(key, 0L)
                }
            }
        }
        cache = map
        return map
    }

    fun getOffsetMs(trackKey: String): Long = synchronized(lock) {
        loadLocked()[trackKey] ?: 0L
    }

    suspend fun setOffsetMs(trackKey: String, offsetMs: Long) = withContext(Dispatchers.IO) {
        val clamped = offsetMs.coerceIn(-15_000L, 15_000L)
        synchronized(lock) {
            val map = loadLocked()
            if (clamped == 0L) map.remove(trackKey) else map[trackKey] = clamped
            runCatching {
                val json = JSONObject()
                map.forEach { (k, v) -> json.put(k, v) }
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.toString(), Charsets.UTF_8)
                if (file.exists()) file.delete()
                tmp.renameTo(file)
            }
        }
    }

    fun allOffsets(): Map<String, Long> = synchronized(lock) {
        loadLocked().toMap()
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            cache = mutableMapOf()
            if (file.exists()) file.delete()
        }
    }
}
