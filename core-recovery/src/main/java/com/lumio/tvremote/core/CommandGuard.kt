package com.lumio.tvremote.core

/**
 * Prevents duplicate rapid commands and accidental repeated Power / non-idempotent commands.
 */
class CommandGuard(
    private val generalDebounceMs: Long = 180L,
    private val powerDebounceMs: Long = 1_500L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val lastSentMap = mutableMapOf<RemoteAction, Long>()

    sealed class GuardDecision {
        data object Allow : GuardDecision()
        data class Suppress(val reason: String) : GuardDecision()
    }

    @Synchronized
    fun evaluate(action: RemoteAction): GuardDecision {
        val now = clockMs()
        val previous = lastSentMap[action]
        val cooldown = if (action == RemoteAction.POWER) powerDebounceMs else generalDebounceMs
        if (previous != null && (now - previous) < cooldown) {
            val remaining = cooldown - (now - previous)
            return GuardDecision.Suppress(
                "Duplicate ${action.label} suppressed (${remaining}ms cooldown remaining).",
            )
        }
        lastSentMap[action] = now
        return GuardDecision.Allow
    }

    @Synchronized
    fun reset() {
        lastSentMap.clear()
    }
}
