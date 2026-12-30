package com.lumio.tvremote.util

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lightweight Android TextToSpeech helper for optional spoken assistant replies.
 * Fails silently if the phone lacks a TTS engine — never crashes the app.
 */
class VoiceTtsHelper(context: Context) {
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false
    private var pendingSpeech: String? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val india = Locale("en", "IN")
                    val res = engine.setLanguage(india)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.setLanguage(Locale.ENGLISH)
                    }
                    ready = true
                    pendingSpeech?.let {
                        pendingSpeech = null
                        speak(it)
                    }
                }
            }
        } catch (_: Exception) {
            tts = null
            ready = false
        }
    }

    fun speak(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        if (!ready) {
            pendingSpeech = cleaned
            return
        }
        try {
            tts?.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, "lumio_assistant_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun stop() {
        pendingSpeech = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        pendingSpeech = null
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ready = false
    }
}
