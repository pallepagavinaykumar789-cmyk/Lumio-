package com.lumio.tvremote.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Reliable Android SpeechRecognizer wrapper for OnePlus/OxygenOS and standard Android phones.
 *
 * Improvements:
 * - Always runs SpeechRecognizer creation, start, and destroy on the Main thread.
 * - Cleans up recognizer instance after every result/error to avoid ERROR_RECOGNIZER_BUSY.
 * - Adds a 10-second listening watchdog timeout so the mic UI never hangs silently.
 * - Forwards normalized RMS audio levels for real-time orb animation.
 * - Suppresses ERROR_CLIENT noise after an explicit user cancel.
 */
class VoiceSearchHelper(
    private val context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onRmsChanged: (Float) -> Unit = {},
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var userCancelled = false

    private val timeoutRunnable = Runnable {
        if (recognizer != null) {
            destroyInternal(notifyListeningStopped = true)
            onError("Voice listening timed out. Tap Speak Again and try once more.")
        }
    }

    fun start() {
        runOnMain {
            destroyInternal(notifyListeningStopped = false)
            userCancelled = false

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onListeningChanged(false)
                onError("Speech recognition service is not available on this phone.")
                return@runOnMain
            }

            val sr = try {
                SpeechRecognizer.createSpeechRecognizer(context)
            } catch (e: Exception) {
                onListeningChanged(false)
                onError("Could not initialize speech recognizer: ${e.message ?: "unavailable"}")
                return@runOnMain
            }
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    resetTimeout()
                    onListeningChanged(true)
                }

                override fun onBeginningOfSpeech() {
                    resetTimeout()
                    onListeningChanged(true)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onRmsChanged(normalized)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    mainHandler.removeCallbacks(timeoutRunnable)
                    onRmsChanged(0f)
                    onListeningChanged(false)
                }

                override fun onError(error: Int) {
                    val wasCancelled = userCancelled
                    destroyInternal(notifyListeningStopped = true)
                    if (wasCancelled && error == SpeechRecognizer.ERROR_CLIENT) return
                    onError(errorMessageFor(error))
                }

                override fun onResults(results: Bundle?) {
                    val match = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    destroyInternal(notifyListeningStopped = true)
                    if (match.isNullOrEmpty()) {
                        onError("No speech recognized. Please try again.")
                    } else {
                        onFinalText(match)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!partial.isNullOrEmpty()) {
                        resetTimeout()
                        onPartialText(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val lang = Locale.getDefault().toLanguageTag()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_200L)
            }
            try {
                resetTimeout()
                onListeningChanged(true)
                sr.startListening(intent)
            } catch (e: Exception) {
                destroyInternal(notifyListeningStopped = true)
                onError("Could not start microphone: ${e.message ?: "unknown error"}")
            }
        }
    }

    fun stop() {
        runOnMain {
            userCancelled = true
            destroyInternal(notifyListeningStopped = true)
        }
    }

    private fun destroyInternal(notifyListeningStopped: Boolean) {
        mainHandler.removeCallbacks(timeoutRunnable)
        val sr = recognizer
        recognizer = null
        if (sr != null) {
            try {
                sr.stopListening()
            } catch (_: Exception) {
            }
            try {
                sr.cancel()
            } catch (_: Exception) {
            }
            try {
                sr.destroy()
            } catch (_: Exception) {
            }
        }
        onRmsChanged(0f)
        if (notifyListeningStopped) {
            onListeningChanged(false)
        }
    }

    private fun resetTimeout() {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, LISTEN_TIMEOUT_MS)
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun errorMessageFor(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error. Check that no other app is using the mic."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognition cancelled."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required. Allow Mic access in Android Settings."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition. Check internet and try again."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Speak clearly and try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer was busy. Wait a moment and tap Speak Again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap Speak Again and speak closer to the mic."
        else -> "Speech recognition error ($code). Try again or use the Keyboard tab."
    }

    companion object {
        private const val LISTEN_TIMEOUT_MS = 10_000L
    }
}
