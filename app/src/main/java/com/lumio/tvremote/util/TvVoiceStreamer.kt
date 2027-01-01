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
            val chunkBuffer = java.io.ByteArrayOutputStream(DEFAULT_FLUSH_BYTES + CHUNK_BYTES)
            try {
                recorder.startRecording()
                val buf = ByteArray(CHUNK_BYTES)
                val startTimeMs = System.currentTimeMillis()
                var heardSpeech = false
                var lastSpeechMs = startTimeMs

                while (isActive && activeSessionId == sessionId) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        val frame = if (read == buf.size) buf.copyOf() else buf.copyOf(read)
                        val rms = computeNormalizedRms(frame)
                        onRmsChanged(rms)

                        val now = System.currentTimeMillis()
                        if (rms > SPEECH_RMS_THRESHOLD) {
                            heardSpeech = true
                            lastSpeechMs = now
                        }

                        chunkBuffer.write(frame)
                        // Emit chunks within [8 KB, 20 KB] so the TV accepts them reliably.
                        if (chunkBuffer.size() >= DEFAULT_FLUSH_BYTES) {
                            val bytes = chunkBuffer.toByteArray()
                            chunkBuffer.reset()
                            for (packet in splitAndPadVoiceChunks(bytes)) {
                                onAudioChunk(sessionId, packet)
                            }
                        }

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
                // Flush any remaining audio padded to at least 8 KB (after splitting > 20 KB).
                if (activeSessionId == sessionId && chunkBuffer.size() > 0) {
                    val tail = chunkBuffer.toByteArray()
                    chunkBuffer.reset()
                    for (packet in splitAndPadVoiceChunks(tail)) {
                        onAudioChunk(sessionId, packet)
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
        private const val CHUNK_BYTES = 1_600 // 100ms capture slice for live RMS / VAD
        const val MIN_VOICE_PACKET_BYTES = 8_192 // Android TV V2 minimum (8 KB)
        const val MAX_VOICE_PACKET_BYTES = 20_480 // Android TV V2 maximum (20 KB)
        private const val DEFAULT_FLUSH_BYTES = 16_000 // ~1.0s PCM chunk safely in [8 KB, 20 KB]
        private const val SPEECH_RMS_THRESHOLD = 0.08f
        private const val SILENCE_AFTER_SPEECH_MS = 1_800L
        private const val INITIAL_NO_SPEECH_MS = 5_500L
        private const val MAX_DURATION_MS = 12_000L

        /**
         * Splits PCM audio into packets <= 20 KB FIRST, then zero-pads any packet < 8 KB
         * so Android TV Remote Service never rejects a trailing micro-chunk.
         */
        fun splitAndPadVoiceChunks(rawPcm: ByteArray): List<ByteArray> {
            if (rawPcm.isEmpty()) return emptyList()
            val out = mutableListOf<ByteArray>()
            var offset = 0
            while (offset < rawPcm.size) {
                val end = minOf(offset + MAX_VOICE_PACKET_BYTES, rawPcm.size)
                val slice = rawPcm.copyOfRange(offset, end)
                if (slice.size < MIN_VOICE_PACKET_BYTES) {
                    val padded = ByteArray(MIN_VOICE_PACKET_BYTES)
                    System.arraycopy(slice, 0, padded, 0, slice.size)
                    out.add(padded)
                } else {
                    out.add(slice)
                }
                offset = end
            }
            return out
        }
    }
}
