package com.lumio.tvremote.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wi-Fi-only connection availability tracker.
 */
class ConnectionManager(@Suppress("UNUSED_PARAMETER") context: Context) {

    private val _selectedMode = MutableStateFlow(ConnectionMode.WIFI)
    val selectedMode: StateFlow<ConnectionMode> = _selectedMode.asStateFlow()

    private val _wifiAvailable = MutableStateFlow(false)
    val wifiAvailable: StateFlow<Boolean> = _wifiAvailable.asStateFlow()

    fun updateWifiAvailability(wifiAvailable: Boolean) {
        _wifiAvailable.value = wifiAvailable
    }
}
