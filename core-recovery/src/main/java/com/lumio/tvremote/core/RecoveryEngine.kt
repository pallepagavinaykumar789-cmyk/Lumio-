package com.lumio.tvremote.core

import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.pow

/**
 * Bounded, exponential-backoff recovery helper that never retries non-idempotent actions
 * (Power, Channel Up/Down, Mute, Play/Pause) automatically.
 */
class RecoveryEngine(
    private val maxAttempts: Int = 3,
    private val baseDelayMs: Long = 350L,
    private val maxDelayMs: Long = 3_000L,
) {
    data class RecoveryOutcome<T>(
        val value: T?,
        val succeeded: Boolean,
        val attemptsMade: Int,
        val errorMessage: String?,
        val recoverySkippedReason: String? = null,
    )

    fun computeBackoffDelayMs(attemptIndex: Int): Long {
        val raw = baseDelayMs * 2.0.pow(attemptIndex.toDouble())
        return min(raw.toLong(), maxDelayMs)
    }

    suspend fun <T> executeWithSafeRecovery(
        component: String,
        isIdempotent: Boolean,
        onDiagnostic: (severity: DiagnosticSeverity, cause: String, actionTaken: String) -> Unit,
        onRecoveryAttempt: () -> Unit,
        operation: suspend () -> Result<T>,
    ): RecoveryOutcome<T> {
        var lastError: String? = null
        val allowedAttempts = if (isIdempotent) maxAttempts else 1

        for (attempt in 0 until allowedAttempts) {
            if (attempt > 0) {
                val backoff = computeBackoffDelayMs(attempt - 1)
                onRecoveryAttempt()
                onDiagnostic(
                    DiagnosticSeverity.RECOVERY,
                    "$component failed (attempt $attempt/$maxAttempts): ${lastError.orEmpty()}",
                    "Waiting ${backoff}ms (exponential backoff) before safe retry #${attempt + 1}",
                )
                delay(backoff)
            }

            val result = try {
                operation()
            } catch (e: Exception) {
                Result.failure(e)
            }

            if (result.isSuccess) {
                if (attempt > 0) {
                    onDiagnostic(
                        DiagnosticSeverity.INFO,
                        "$component recovered",
                        "Succeeded on retry attempt #${attempt + 1}",
                    )
                }
                return RecoveryOutcome(
                    value = result.getOrNull(),
                    succeeded = true,
                    attemptsMade = attempt + 1,
                    errorMessage = null,
                )
            }

            lastError = result.exceptionOrNull()?.let {
                "${it::class.java.simpleName}: ${it.message ?: "Unknown error"}"
            } ?: "Unknown failure"

            onDiagnostic(
                DiagnosticSeverity.ERROR,
                "$component error: $lastError",
                if (isIdempotent && attempt + 1 < allowedAttempts) {
                    "Scheduled bounded retry"
                } else {
                    "No automatic retry"
                },
            )
        }

        val skipReason = if (!isIdempotent) {
            "Non-idempotent operation: automatic retry disabled to avoid duplicate TV commands."
        } else {
            null
        }
        return RecoveryOutcome(
            value = null,
            succeeded = false,
            attemptsMade = allowedAttempts,
            errorMessage = lastError,
            recoverySkippedReason = skipReason,
        )
    }
}
