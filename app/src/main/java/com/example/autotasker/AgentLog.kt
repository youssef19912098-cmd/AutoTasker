package com.example.autotasker

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared live execution log so the user can see every step the local agent
 * or AI brain takes across the device.
 */
object AgentLog {
    private const val MAX_LINES = 80
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun setBusy(busy: Boolean) {
        _isBusy.value = busy
    }

    fun add(message: String) {
        val stamp = timeFormat.format(Date())
        val entry = "[$stamp] $message"
        val updated = (_logs.value + entry).takeLast(MAX_LINES)
        _logs.value = updated
    }

    fun clear() {
        _logs.value = emptyList()
    }
}
