package com.lumio.tvremote.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Intelligent dual-mode connection manager.
 *
 * Guarantees:
 * - Persists user's preferred control mode (IR vs Wi-Fi).
 * - Never auto-switches modes mid-command to avoid sending duplicate commands.
 * - Tracks live availability of each transport separately.
 */
class ConnectionManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _selectedMode = MutableStateFlow(loadSavedMode())
    val selectedMode: StateFlow<ConnectionMode> = _selectedMode.asStateFlow()

    private val _irAvailable = MutableStateFlow(false)
    val irAvailable: StateFlow<Boolean> = _irAvailable.asStateFlow()

    private val _wifiAvailable = MutableStateFlow(false)
    val wifiAvailable: StateFlow<Boolean> = _wifiAvailable.asStateFlow()

    fun selectMode(mode: ConnectionMode) {
        _selectedMode.value = mode
        prefs.edit().putString(KEY_SELECTED_MODE, mode.name).apply()
    }

    fun updateAvailability(irAvailable: Boolean, wifiAvailable: Boolean) {
        _irAvailable.value = irAvailable
        _wifiAvailable.value = wifiAvailable
    }

    private fun loadSavedMode(): ConnectionMode {
        val raw = prefs.getString(KEY_SELECTED_MODE, ConnectionMode.INFRARED.name)
        return ConnectionMode.entries.firstOrNull { it.name == raw } ?: ConnectionMode.INFRARED
    }

    companion object {
        private const val PREFS_NAME = "lumio_remote_prefs"
        private const val KEY_SELECTED_MODE = "selected_connection_mode"
    }
}
