package com.lumio.tvremote.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Tracks real runtime health metrics, error counts, recovery attempts, and diagnostic logs.
 */
class HealthMonitor {

    private val nextLogId = AtomicLong(1L)

    private val _snapshot = MutableStateFlow(HealthSnapshot())
    val snapshot: StateFlow<HealthSnapshot> = _snapshot.asStateFlow()

    private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

    fun refreshMemoryMetrics() {
        val runtime = Runtime.getRuntime()
        val usedBytes = runtime.totalMemory() - runtime.freeMemory()
        val usedMb = usedBytes / (1024.0 * 1024.0)
        val maxMb = runtime.maxMemory() / (1024.0 * 1024.0)
        _snapshot.update { it.copy(memoryUsedMb = usedMb, memoryMaxMb = maxMb) }
    }

    fun updateWifiHealth(status: HealthIndicator, detail: String) {
        _snapshot.update { it.copy(wifiStatus = status, wifiDetail = detail) }
        refreshMemoryMetrics()
    }

    fun updateTvConnectionHealth(status: HealthIndicator, detail: String) {
        _snapshot.update { it.copy(tvConnectionStatus = status, tvDetail = detail) }
        refreshMemoryMetrics()
    }

    fun recordSuccessfulCommand(label: String) {
        _snapshot.update {
            it.copy(
                commandResponseStatus = HealthIndicator.GREEN,
                lastSuccessfulCommand = label,
                lastSuccessfulCommandAtMs = System.currentTimeMillis(),
            )
        }
        refreshMemoryMetrics()
    }

    fun recordCommandFailure(component: String, reason: String) {
        _snapshot.update {
            it.copy(
                commandResponseStatus = HealthIndicator.RED,
                errorCount = it.errorCount + 1,
            )
        }
        addLog(DiagnosticSeverity.ERROR, component, reason, "Logged safely; no crash")
    }

    fun recordRecoveryAttempt() {
        _snapshot.update { it.copy(recoveryAttemptCount = it.recoveryAttemptCount + 1) }
    }

    fun addLog(
        severity: DiagnosticSeverity,
        component: String,
        cause: String,
        actionTaken: String,
    ) {
        val entry = DiagnosticLogEntry(
            id = nextLogId.getAndIncrement(),
            timestampEpochMs = System.currentTimeMillis(),
            severity = severity,
            component = component,
            cause = cause,
            actionTaken = actionTaken,
        )
        _logs.update { current -> (listOf(entry) + current).take(100) }
    }
}
