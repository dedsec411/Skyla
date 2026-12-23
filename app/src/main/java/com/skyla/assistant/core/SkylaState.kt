package com.skyla.assistant.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Mode { OFF, LOADING, SLEEPING, WAKE, LISTENING, THINKING, SPEAKING }

data class SkylaStatus(
    val mode: Mode = Mode.OFF,
    val heard: String = "",
    val reply: String = "",
    val online: Boolean = false,
    val error: String = ""
)

object SkylaState {
    private val _status = MutableStateFlow(SkylaStatus())
    val status: StateFlow<SkylaStatus> = _status.asStateFlow()

    private val _level = MutableStateFlow(0f)
    val levels: StateFlow<Float> = _level.asStateFlow()

    @Volatile
    var homeVisible: Boolean = false

    fun set(mode: Mode) {
        if (mode != Mode.LISTENING && mode != Mode.SPEAKING) _level.value = 0f
        if (_status.value.mode != mode) _status.value = _status.value.copy(mode = mode)
    }

    fun heard(text: String) {
        _status.value = _status.value.copy(heard = text)
    }

    fun reply(text: String) {
        _status.value = _status.value.copy(reply = text)
    }

    fun level(v: Float) {
        if (kotlin.math.abs(_level.value - v) > 0.02f) _level.value = v
    }

    fun online(v: Boolean) {
        if (_status.value.online != v) _status.value = _status.value.copy(online = v)
    }

    fun error(text: String) {
        _status.value = _status.value.copy(error = text)
    }
}
