package com.skyla.assistant.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(val time: Long, val tag: String, val text: String)

object SkylaLog {
    private const val MAX = 300
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun add(tag: String, text: String) {
        try {
            if (com.skyla.assistant.BuildConfig.DEBUG) android.util.Log.i("Skyla", "$tag | $text")
        } catch (_: Throwable) {
        }
        val list = _entries.value.toMutableList()
        list.add(LogEntry(System.currentTimeMillis(), tag, text.take(600)))
        while (list.size > MAX) list.removeAt(0)
        _entries.value = list
    }

    fun words(who: String, text: String) {
        if (Prefs.logWords && text.isNotBlank()) add("WORDS", "$who: ${text.take(160)}")
    }

    fun error(tag: String, t: Throwable) {
        add(tag, "${t.javaClass.simpleName} @ ${t.stackTrace.take(3).joinToString(" < ") { "${it.fileName}:${it.lineNumber}" }}")
    }

    @Synchronized fun forgetWords() {
        _entries.value = _entries.value.filter { it.tag != "WORDS" }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun format(e: LogEntry) = "${fmt.format(Date(e.time))}  ${e.tag.padEnd(7)} ${e.text}"

    fun dump(): String = _entries.value.joinToString("\n") { format(it) }
}
