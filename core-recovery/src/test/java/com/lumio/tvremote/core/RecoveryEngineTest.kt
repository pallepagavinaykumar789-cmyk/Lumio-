package com.lumio.tvremote.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryEngineTest {

    @Test
    fun idempotentOperation_retriesAndRecovers() = runBlocking {
        val engine = RecoveryEngine(maxAttempts = 3, baseDelayMs = 1L, maxDelayMs = 5L)
        var calls = 0
        var recoveries = 0

        val outcome = engine.executeWithSafeRecovery(
            component = "TestProbe",
            isIdempotent = true,
            onDiagnostic = { _, _, _ -> },
            onRecoveryAttempt = { recoveries++ },
        ) {
            calls++
            if (calls < 2) Result.failure(IllegalStateException("Transient socket reset"))
            else Result.success("OK")
        }

        assertTrue(outcome.succeeded)
        assertEquals(2, outcome.attemptsMade)
        assertEquals(1, recoveries)
    }

    @Test
    fun nonIdempotentOperation_neverRetriesAutomatically() = runBlocking {
        val engine = RecoveryEngine(maxAttempts = 3, baseDelayMs = 1L, maxDelayMs = 5L)
        var calls = 0

        val outcome = engine.executeWithSafeRecovery<Unit>(
            component = "PowerCommand",
            isIdempotent = false,
            onDiagnostic = { _, _, _ -> },
            onRecoveryAttempt = {},
        ) {
            calls++
            Result.failure(RuntimeException("Timeout"))
        }

        assertFalse(outcome.succeeded)
        assertEquals(1, calls)
        assertEquals(1, outcome.attemptsMade)
        assertTrue(outcome.recoverySkippedReason != null)
    }
}
