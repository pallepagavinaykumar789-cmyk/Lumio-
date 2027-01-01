package com.lumio.tvremote.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvVoiceStreamerTest {

    @Test
    fun splitAndPadVoiceChunks_padsSmallChunksToMinimum8Kb() {
        val tiny = ByteArray(1_600) { 0x11 }
        val packets = TvVoiceStreamer.splitAndPadVoiceChunks(tiny)
        assertEquals(1, packets.size)
        assertEquals(TvVoiceStreamer.MIN_VOICE_PACKET_BYTES, packets[0].size)
        assertEquals(0x11.toByte(), packets[0][0])
        assertEquals(0x11.toByte(), packets[0][1_599])
        assertEquals(0.toByte(), packets[0][1_600])
    }

    @Test
    fun splitAndPadVoiceChunks_splitsAfterMaxAndPadsTrailingMicroChunk() {
        // 20,480 + 1,000 bytes: first packet 20,480, second packet padded from 1,000 to 8,192.
        val over = ByteArray(TvVoiceStreamer.MAX_VOICE_PACKET_BYTES + 1_000) { 0x22 }
        val packets = TvVoiceStreamer.splitAndPadVoiceChunks(over)
        assertEquals(2, packets.size)
        assertEquals(TvVoiceStreamer.MAX_VOICE_PACKET_BYTES, packets[0].size)
        assertEquals(TvVoiceStreamer.MIN_VOICE_PACKET_BYTES, packets[1].size)
        assertTrue(packets.all { it.size in TvVoiceStreamer.MIN_VOICE_PACKET_BYTES..TvVoiceStreamer.MAX_VOICE_PACKET_BYTES })
    }

    @Test
    fun splitAndPadVoiceChunks_emptyReturnsEmptyList() {
        assertTrue(TvVoiceStreamer.splitAndPadVoiceChunks(ByteArray(0)).isEmpty())
    }
}
