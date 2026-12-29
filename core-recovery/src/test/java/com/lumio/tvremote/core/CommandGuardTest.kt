package com.lumio.tvremote.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandGuardTest {

    @Test
    fun evaluate_suppressesRapidDuplicatePowerCommand() {
        var fakeTime = 1_000L
        val guard = CommandGuard(generalDebounceMs = 200L, powerDebounceMs = 1_500L) { fakeTime }

        assertEquals(CommandGuard.GuardDecision.Allow, guard.evaluate(RemoteAction.POWER))
        fakeTime = 1_500L
        assertTrue(guard.evaluate(RemoteAction.POWER) is CommandGuard.GuardDecision.Suppress)
        fakeTime = 2_600L
        assertEquals(CommandGuard.GuardDecision.Allow, guard.evaluate(RemoteAction.POWER))
    }

    @Test
    fun evaluate_allowsDistinctCommandsImmediately() {
        var fakeTime = 1_000L
        val guard = CommandGuard(generalDebounceMs = 200L, powerDebounceMs = 1_500L) { fakeTime }

        assertEquals(CommandGuard.GuardDecision.Allow, guard.evaluate(RemoteAction.VOLUME_UP))
        fakeTime = 1_010L
        assertEquals(CommandGuard.GuardDecision.Allow, guard.evaluate(RemoteAction.VOLUME_DOWN))
    }
}
