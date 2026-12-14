package com.frerox.toolz.util.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkAccessTest {

    @Test
    fun `RFC1918 and link-local v4 are LAN`() {
        for (ip in listOf("10.0.0.5", "172.16.0.1", "172.31.255.1", "192.168.1.20", "169.254.1.1", "100.64.0.1", "100.127.0.1", "127.0.0.1", "255.255.255.255", "224.0.0.251")) {
            assertTrue("$ip must be LAN", LocalNetworkAccess.isLanAddress(ip))
        }
    }

    @Test
    fun `public v4 is not LAN`() {
        for (ip in listOf("8.8.8.8", "172.15.0.1", "172.32.0.1", "100.63.0.1", "100.128.0.1", "192.169.0.1")) {
            assertFalse("$ip must not be LAN", LocalNetworkAccess.isLanAddress(ip))
        }
    }

    @Test
    fun `v6 link-local ULA multicast loopback are LAN`() {
        for (ip in listOf("fe80::1", "fe90::1", "fea0::1", "feb0::1", "fc00::1", "fd12::1", "ff02::fb", "::1")) {
            assertTrue("$ip must be LAN", LocalNetworkAccess.isLanAddress(ip))
        }
        assertFalse(LocalNetworkAccess.isLanAddress("2606:4700:4700::1111"))
    }

    @Test
    fun `zone ids and garbage handled`() {
        assertTrue(LocalNetworkAccess.isLanAddress("192.168.0.2%wlan0"))
        assertTrue(LocalNetworkAccess.isLanAddress("fe80::1%wlan0"))
        assertFalse(LocalNetworkAccess.isLanAddress("not-an-ip"))
        assertFalse(LocalNetworkAccess.isLanAddress("999.1.1.1"))
    }
}
