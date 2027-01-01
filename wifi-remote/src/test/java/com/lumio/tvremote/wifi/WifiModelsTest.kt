package com.lumio.tvremote.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiModelsTest {

    @Test
    fun validator_acceptsValidIpv4AndHostname() {
        assertTrue(IpAddressValidator.isValidIpv4OrHostname("192.168.1.42"))
        assertTrue(IpAddressValidator.isValidIpv4OrHostname("lumio-tv.local"))
    }

    @Test
    fun validator_rejectsInvalidAddresses() {
        assertFalse(IpAddressValidator.isValidIpv4OrHostname(""))
        assertFalse(IpAddressValidator.isValidIpv4OrHostname("999.999.1.1"))
        assertFalse(IpAddressValidator.isValidIpv4OrHostname("bad host"))
    }

    @Test
    fun discoveredTv_flagsLumioMatch() {
        val lumio = DiscoveredTv("Lumio Vision 9", "192.168.1.25", 6466, "_androidtvremote2._tcp.")
        val other = DiscoveredTv("Living Room Box", "192.168.1.26", 6466, "_androidtvremote2._tcp.")
        assertTrue(lumio.isLumioMatch)
        assertFalse(other.isLumioMatch)
    }

    @Test
    fun tvKeyCodes_matchAndroidKeyEventSpec() {
        assertEquals(174, TvKeyCode.BOOKMARK.keyCode)
        assertEquals(178, TvKeyCode.TV_INPUT.keyCode)
        assertEquals(170, TvKeyCode.TV.keyCode)
        assertEquals(126, TvKeyCode.MEDIA_PLAY.keyCode)
        assertEquals(127, TvKeyCode.MEDIA_PAUSE.keyCode)
        assertEquals(86, TvKeyCode.MEDIA_STOP.keyCode)
        assertEquals(89, TvKeyCode.MEDIA_REWIND.keyCode)
        assertEquals(90, TvKeyCode.MEDIA_FAST_FORWARD.keyCode)
    }

    @Test
    fun companionPackageValidator_acceptsOfficialTldrAndRejectsInvalid() {
        assertTrue(TvCompanionClient.isValidPackageName("ai.lumiolabs.tldr"))
        assertTrue(TvCompanionClient.isValidPackageName("com.netflix.ninja"))
        assertTrue(TvCompanionClient.isValidPackageName("com.google.android.youtube.tv"))
        assertFalse(TvCompanionClient.isValidPackageName(""))
        assertFalse(TvCompanionClient.isValidPackageName("ai"))
        assertFalse(TvCompanionClient.isValidPackageName("bad pkg"))
        assertFalse(TvCompanionClient.isValidPackageName("../etc/passwd"))
        assertFalse(TvCompanionClient.isValidPackageName("market://launch?id=ai.lumiolabs.tldr"))
    }
}
