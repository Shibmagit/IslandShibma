package com.shibma.island.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Zero-disk, bounded in-memory ring buffer for Diagnostics.
 */
object DiagnosticsLog {
    private const val MAX_ENTRIES = 150
    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>(MAX_ENTRIES)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun log(tag: String, message: String) {
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(LogEntry(System.currentTimeMillis(), tag, message))
            _entries.value = buffer.toList().asReversed()
        }
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }

    fun exportText(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return _entries.value.asReversed().joinToString("\n") {
            "${fmt.format(Date(it.timestampMs))} [${it.tag}] ${it.message}"
        }
    }
}
