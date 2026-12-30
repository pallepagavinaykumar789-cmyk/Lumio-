package com.lumio.tvremote.util

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Streams real live microphone audio as 16-bit signed linear PCM, mono, 8000 Hz
 * for Android TV Remote Protocol V2 (RemoteVoicePayload).
 *
 * Includes:
 * - RMS voice activity tracking for UI pulsing & automatic silence stop
 * - Hard 12-second max recording cap to avoid stuck mic sessions
 * - Guaranteed AudioRecord stop/release cleanup on cancel or error
 */
class TvVoiceStreamer(
    private val scope: CoroutineScope,
    private val onAudioChunk: suspend (sessionId: Int, pcmBytes: ByteArray) -> Unit,
    private val onRmsChanged: (normalizedLevel: Float) -> Unit,
    private val onCompleted: (sessionId: Int, reason: String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var streamJob: Job? = null
    @Volatile private var activeSessionId: Int = -1

    fun isStreaming(): Boolean = streamJob?.isActive == true

    @SuppressLint("MissingPermission")
    fun startStreaming(sessionId: Int) {
        stop(notifyEnd = false)
        activeSessionId = sessionId

        streamJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE_HZ, CHANNEL_CONFIG, AUDIO_FORMAT)
            if (minBuf <= 0) {
                onError("Phone microphone does not support 8 kHz PCM audio recording.")
                return@launch
            }
            val bufferSize = maxOf(minBuf, CHUNK_BYTES * 2)

            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE_HZ,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSize,
                )
            } catch (e: Exception) {
                onError("Could not initialize microphone: ${e.message ?: "permission denied"}")
                return@launch
            }

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                try { recorder.release() } catch (_: Exception) {}
                onError("Microphone failed to initialize for TV voice streaming.")
                return@launch
            }

            var endReason = "Finished speaking"
            try {
                recorder.startRecording()
                val buf = ByteArray(CHUNK_BYTES)
                val startTimeMs = System.currentTimeMillis()
                var heardSpeech = false
                var lastSpeechMs = startTimeMs

                while (isActive && activeSessionId == sessionId) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        val chunk = if (read == buf.size) buf.copyOf() else buf.copyOf(read)
                        val rms = computeNormalizedRms(chunk)
                        onRmsChanged(rms)

                        val now = System.currentTimeMillis()
                        if (rms > SPEECH_RMS_THRESHOLD) {
                            heardSpeech = true
                            lastSpeechMs = now
                        }

                        onAudioChunk(sessionId, chunk)

                        if (now - startTimeMs >= MAX_DURATION_MS) {
                            endReason = "Max recording length reached"
                            break
                        }
                        if (heardSpeech && now - lastSpeechMs >= SILENCE_AFTER_SPEECH_MS) {
                            endReason = "Silence detected"
                            break
                        }
                        if (!heardSpeech && now - startTimeMs >= INITIAL_NO_SPEECH_MS) {
                            endReason = "No speech detected"
                            break
                        }
                    } else if (read < 0) {
                        onError("Microphone read error ($read).")
                        endReason = "Read error"
                        break
                    }
                }
            } catch (e: Exception) {
                onError("Voice streaming interrupted: ${e.message ?: e::class.java.simpleName}")
                endReason = "Interrupted"
            } finally {
                onRmsChanged(0f)
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: Exception) {}
                try {
                    recorder.release()
                } catch (_: Exception) {}
                if (activeSessionId == sessionId) {
                    activeSessionId = -1
                    onCompleted(sessionId, endReason)
                }
            }
        }
    }

    fun stop(notifyEnd: Boolean = true) {
        val endedSession = activeSessionId
        activeSessionId = -1
        streamJob?.cancel()
        streamJob = null
        onRmsChanged(0f)
        if (notifyEnd && endedSession >= 0) {
            onCompleted(endedSession, "Stopped by user")
        }
    }

    private fun computeNormalizedRms(pcm16Le: ByteArray): Float {
        val samples = pcm16Le.size / 2
        if (samples <= 0) return 0f
        var sumSq = 0.0
        var i = 0
        while (i + 1 < pcm16Le.size) {
            val lo = pcm16Le[i].toInt() and 0xFF
            val hi = pcm16Le[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sumSq += sample * sample
            i += 2
        }
        val rms = sqrt(sumSq / samples) / 32768.0
        return (rms * 8.0).coerceIn(0.0, 1.0).toFloat()
    }

    companion object {
        const val SAMPLE_RATE_HZ = 8_000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val CHUNK_BYTES = 1_600 // 100ms of 16-bit mono @ 8kHz
        private const val SPEECH_RMS_THRESHOLD = 0.08f
        private const val SILENCE_AFTER_SPEECH_MS = 1_800L
        private const val INITIAL_NO_SPEECH_MS = 5_500L
        private const val MAX_DURATION_MS = 12_000L
    }
}
