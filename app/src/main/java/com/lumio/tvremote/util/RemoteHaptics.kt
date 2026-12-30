package com.lumio.tvremote.util

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View

enum class HapticStrength(val label: String) {
    OFF("Off"),
    VERY_LIGHT("Very Light (2/10)"),
    LIGHT("Light"),
    MEDIUM("Medium"),
}

object RemoteHaptics {

    private const val MIN_TAP_INTERVAL_MS = 65L
    @Volatile private var lastTapElapsedMs: Long = 0L

    fun triggerTap(view: View, strength: HapticStrength) {
        if (strength == HapticStrength.OFF) return
        if (!systemEnabled(view.context)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastTapElapsedMs < MIN_TAP_INTERVAL_MS) return
        lastTapElapsedMs = now

        val constant = when (strength) {
            HapticStrength.OFF -> return
            HapticStrength.VERY_LIGHT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                HapticFeedbackConstants.TEXT_HANDLE_MOVE
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            HapticStrength.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
            HapticStrength.MEDIUM -> HapticFeedbackConstants.VIRTUAL_KEY
        }
        try {
            view.performHapticFeedback(constant)
        } catch (_: Exception) {
        }
    }

    private fun systemEnabled(context: Context): Boolean = try {
        Settings.System.getInt(
            context.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            1,
        ) == 1
    } catch (_: Exception) {
        true
    }
}
