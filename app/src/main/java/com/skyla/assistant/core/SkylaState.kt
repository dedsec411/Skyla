package com.skyla.assistant.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Mode { OFF, LOADING, SLEEPING, WAKE, LISTENING, THINKING, SPEAKING }

data class SkylaStatus(
    val mode: Mode = Mode.OFF,
    val heard: String = "",
    val reply: String = "",
    val level: Float = 0f,
    val online: Boolean = false,
    val error: String = ""
)

object SkylaState {
    private val _status = MutableStateFlow(SkylaStatus())
    val status: StateFlow<SkylaStatus> = _status.asStateFlow()

    @Volatile
    var homeVisible: Boolean = false

    fun set(mode: Mode) {
        _status.value = _status.value.copy(mode = mode, level = if (mode == Mode.LISTENING || mode == Mode.SPEAKING) _status.value.level else 0f)
    }

    fun heard(text: String) {
        _status.value = _status.value.copy(heard = text)
    }

    fun reply(text: String) {
        _status.value = _status.value.copy(reply = text)
    }

    fun level(v: Float) {
        val cur = _status.value
        if (kotlin.math.abs(cur.level - v) > 0.02f) _status.value = cur.copy(level = v)
    }

    fun online(v: Boolean) {
        if (_status.value.online != v) _status.value = _status.value.copy(online = v)
    }

    fun error(text: String) {
        _status.value = _status.value.copy(error = text)
    }
}
