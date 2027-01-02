package com.lumio.tvremote.wifi

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class AndroidTvV2ProtocolTest {

    @Test
    fun pairingRequest_roundTripsLengthDelimitedFrame() {
        val framed = AndroidTvV2Client.buildPairingRequest("atvremote", "Lumio TV Remote")
        val payload = ProtobufLite.readDelimitedFrame(ByteArrayInputStream(framed))!!
        val msg = ProtobufLite.decode(payload)

        assertEquals(2L, ProtobufLite.getVarint(msg, 1)) // protocol_version = 2
        assertEquals(200L, ProtobufLite.getVarint(msg, 2)) // status = STATUS_OK
        val req = ProtobufLite.getMessage(msg, 10)!!
        assertEquals("atvremote", ProtobufLite.getString(req, 1))
        assertEquals("Lumio TV Remote", ProtobufLite.getString(req, 2))
    }

    @Test
    fun pairingOptionAndConfiguration_encodeHexLength6RoleInput() {
        val optPayload = ProtobufLite.readDelimitedFrame(ByteArrayInputStream(AndroidTvV2Client.buildPairingOption()))!!
        val opt = ProtobufLite.getMessage(ProtobufLite.decode(optPayload), 20)!!
        val enc = ProtobufLite.getMessage(opt, 1)!!
        assertEquals(3L, ProtobufLite.getVarint(enc, 1)) // ENCODING_TYPE_HEXADECIMAL
        assertEquals(6L, ProtobufLite.getVarint(enc, 2)) // CODE_LENGTH
        assertEquals(1L, ProtobufLite.getVarint(opt, 3)) // preferred_role = INPUT

        val cfgPayload = ProtobufLite.readDelimitedFrame(ByteArrayInputStream(AndroidTvV2Client.buildPairingConfiguration()))!!
        val cfg = ProtobufLite.getMessage(ProtobufLite.decode(cfgPayload), 30)!!
        val cfgEnc = ProtobufLite.getMessage(cfg, 1)!!
        assertEquals(3L, ProtobufLite.getVarint(cfgEnc, 1))
        assertEquals(6L, ProtobufLite.getVarint(cfgEnc, 2))
        assertEquals(1L, ProtobufLite.getVarint(cfg, 2)) // client_role = INPUT
    }

    @Test
    fun pairingSecret_encodesExactBytes() {
        val secret = ByteArray(32) { it.toByte() }
        val payload = ProtobufLite.readDelimitedFrame(ByteArrayInputStream(AndroidTvV2Client.buildPairingSecret(secret)))!!
        val body = ProtobufLite.getMessage(ProtobufLite.decode(payload), 40)!!
        assertArrayEquals(secret, ProtobufLite.getBytes(body, 1))
    }

    @Test
    fun remoteKeyInjectAndAppLink_roundTripProperly() {
        val keyFrame = AndroidTvV2Client.buildRemoteKeyInject(TvKeyCode.VOLUME_UP.keyCode, AndroidTvV2Client.DIRECTION_SHORT)
        val keyBody = ProtobufLite.getMessage(ProtobufLite.decode(ProtobufLite.readDelimitedFrame(ByteArrayInputStream(keyFrame))!!), 10)!!
        assertEquals(24L, ProtobufLite.getVarint(keyBody, 1))
        assertEquals(3L, ProtobufLite.getVarint(keyBody, 2))

        val linkFrame = AndroidTvV2Client.buildRemoteAppLinkLaunch("https://www.netflix.com/title")
        val linkBody = ProtobufLite.getMessage(ProtobufLite.decode(ProtobufLite.readDelimitedFrame(ByteArrayInputStream(linkFrame))!!), 90)!!
        assertEquals("https://www.netflix.com/title", ProtobufLite.getString(linkBody, 1))
        assertTrue(ProtobufLite.has(linkBody, 1))
    }

    @Test
    fun remoteImeBatchEdit_encodesTextAndCounters() {
        val frame = AndroidTvV2Client.buildRemoteImeBatchEdit(
            imeCounter = 7L,
            fieldCounter = 3L,
            text = "inception",
        )
        val root = ProtobufLite.decode(ProtobufLite.readDelimitedFrame(ByteArrayInputStream(frame))!!)
        val body = ProtobufLite.getMessage(root, 21)!!
        assertEquals(7L, ProtobufLite.getVarint(body, 1))
        assertEquals(3L, ProtobufLite.getVarint(body, 2))
        val edit = ProtobufLite.getMessage(body, 3)!!
        assertEquals(1L, ProtobufLite.getVarint(edit, 1))
        val imeObj = ProtobufLite.getMessage(edit, 2)!!
        assertEquals("inception", ProtobufLite.getString(imeObj, 3))
    }

    @Test
    fun tldrAppLinkLaunch_encodesConfirmedPackage() {
        val link = "market://launch?id=ai.lumiolabs.tldr"
        val frame = AndroidTvV2Client.buildRemoteAppLinkLaunch(link)
        val body = ProtobufLite.getMessage(
            ProtobufLite.decode(ProtobufLite.readDelimitedFrame(ByteArrayInputStream(frame))!!),
            90,
        )!!
        assertEquals(link, ProtobufLite.getString(body, 1))
    }

    @Test
    fun remoteImeBatchEdit_supportsFullRangeReplacementAndUnicode() {
        val frame = AndroidTvV2Client.buildRemoteImeBatchEdit(
            imeCounter = 4L,
            fieldCounter = 2L,
            text = "తెలుగు cat videos",
            start = 0,
            end = 4,
        )
        val root = ProtobufLite.decode(ProtobufLite.readDelimitedFrame(ByteArrayInputStream(frame))!!)
        val body = ProtobufLite.getMessage(root, 21)!!
        assertEquals(4L, ProtobufLite.getVarint(body, 1))
        assertEquals(2L, ProtobufLite.getVarint(body, 2))
        val edit = ProtobufLite.getMessage(body, 3)!!
        val imeObj = ProtobufLite.getMessage(edit, 2)!!
        assertEquals(0L, ProtobufLite.getVarint(imeObj, 1))
        assertEquals(4L, ProtobufLite.getVarint(imeObj, 2))
        assertEquals("తెలుగు cat videos", ProtobufLite.getString(imeObj, 3))
    }

    @Test
    fun tvConfigureInfo_decodesDeviceAndFeatures() {
        val dev = ProtobufLite.Writer()
            .string(1, "Vision 9")
            .string(2, "Lumio")
            .string(5, "com.google.android.tv.remote.service")
            .string(6, "5.2.0")
        val cfg = ProtobufLite.Writer()
            .varint(1, 623L) // PING | KEY | IME | VOICE | POWER | VOLUME | APP_LINK
            .message(2, dev)
        val decoded = ProtobufLite.decode(cfg.toByteArray())
        val info = AndroidTvV2Client.parseTvConfigureInfo(decoded)

        assertTrue(info.configured)
        assertEquals("Lumio Vision 9", info.displayName())
        assertEquals("com.google.android.tv.remote.service", info.packageName)
        assertEquals("5.2.0", info.appVersion)
        assertTrue(info.supportsPing)
        assertTrue(info.supportsKey)
        assertTrue(info.supportsIme)
        assertTrue(info.supportsVoice)
        assertTrue(info.supportsPower)
        assertTrue(info.supportsVolume)
        assertTrue(info.supportsAppLink)
    }

    @Test
    fun tvSystemInfo_reportsMissingImeAndVoiceHonestly() {
        val cfg = ProtobufLite.Writer().varint(1, AndroidTvV2Client.FEATURE_KEY)
        val info = AndroidTvV2Client.parseTvConfigureInfo(ProtobufLite.decode(cfg.toByteArray()))
        assertTrue(info.supportsKey)
        assertEquals(false, info.supportsIme)
        assertEquals(false, info.supportsVoice)
        assertEquals("KEY", info.featureSummary())
    }

    @Test
    fun imeOverlayDetection_keepsFocusForSearchAndKeyboardOverlays() {
        assertTrue(AndroidTvV2Client.isImeOrSearchOverlay("com.google.android.katniss"))
        assertTrue(AndroidTvV2Client.isImeOrSearchOverlay("com.google.android.inputmethod.latin"))
        assertTrue(AndroidTvV2Client.isImeOrSearchOverlay("com.google.android.tv.remote.service"))
        assertEquals(false, AndroidTvV2Client.isImeOrSearchOverlay("com.netflix.ninja"))
        assertEquals(false, AndroidTvV2Client.isImeOrSearchOverlay("com.google.android.youtube.tv"))
    }

    @Test
    fun clearBackspaceCount_matchesTypedLengthAndBoundsSafely() {
        assertEquals(12, AndroidTvV2Client.computeClearBackspaceCount(0, 0))
        assertEquals(20, AndroidTvV2Client.computeClearBackspaceCount(20, 5))
        assertEquals(24, AndroidTvV2Client.computeClearBackspaceCount(4, 24))
        assertEquals(40, AndroidTvV2Client.computeClearBackspaceCount(80, 10))
    }
}
