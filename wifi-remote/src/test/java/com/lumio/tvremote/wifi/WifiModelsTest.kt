package com.lumio.tvremote.wifi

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
}
