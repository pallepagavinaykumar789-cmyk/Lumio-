package com.lumio.tvremote.wifi

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceProtocolV2Test {

    @Test
    fun voiceBegin_encodesField30WithSessionId() {
        val frame = AndroidTvV2Client.buildRemoteVoiceBegin(sessionId = 7)
        // Strip leading varint frame length
        val payload = frame.copyOfRange(1, frame.size)
        val decoded = ProtobufLite.decode(payload)
        assertTrue(ProtobufLite.has(decoded, 30))
        val body = ProtobufLite.getMessage(decoded, 30)!!
        assertEquals(7L, ProtobufLite.getVarint(body, 1))
    }

    @Test
    fun voicePayload_encodesField31WithSessionIdAndPcmBytes() {
        val pcm = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val frame = AndroidTvV2Client.buildRemoteVoicePayload(sessionId = 3, samples = pcm)
        val payload = frame.copyOfRange(1, frame.size)
        val decoded = ProtobufLite.decode(payload)
        assertTrue(ProtobufLite.has(decoded, 31))
        val body = ProtobufLite.getMessage(decoded, 31)!!
        assertEquals(3L, ProtobufLite.getVarint(body, 1))
        assertArrayEquals(pcm, ProtobufLite.getBytes(body, 2))
    }

    @Test
    fun voiceEnd_encodesField32WithSessionId() {
        val frame = AndroidTvV2Client.buildRemoteVoiceEnd(sessionId = 3)
        val payload = frame.copyOfRange(1, frame.size)
        val decoded = ProtobufLite.decode(payload)
        assertTrue(ProtobufLite.has(decoded, 32))
        val body = ProtobufLite.getMessage(decoded, 32)!!
        assertEquals(3L, ProtobufLite.getVarint(body, 1))
    }

    @Test
    fun assistKeyCodes_matchAndroidKeyEventSpec() {
        assertEquals(219, TvKeyCode.ASSIST.keyCode)
        assertEquals(231, TvKeyCode.VOICE_ASSIST.keyCode)
    }
}
