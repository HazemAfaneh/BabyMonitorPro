package com.hazemafaneh.babymonitorpro.discovery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LanTest {

    @Test
    fun aKnownHostOnThisNetworkIsAskedFirst() {
        val candidates = Lan.candidates(
            ownAddresses = listOf("192.168.1.32"),
            knownHosts = listOf("192.168.1.38", "nursery.example.com"),
        )

        assertEquals("192.168.1.38", candidates.first())
        assertFalse("nursery.example.com" in candidates)
    }

    @Test
    fun theBlockAroundThisDeviceIsSwept() {
        val candidates = Lan.candidates(ownAddresses = listOf("10.0.0.7"))

        assertTrue("10.0.0.1" in candidates)
        assertTrue("10.0.0.254" in candidates)
        assertFalse("10.0.0.7" in candidates)
    }

    @Test
    fun loopbackAndLinkLocalAreNeverSwept() {
        assertTrue(Lan.candidates(ownAddresses = listOf("127.0.0.1", "169.254.4.4")).isEmpty())
    }

    @Test
    fun vpnAndInternetAddressesAreNotLocal() {
        for (host in listOf("192.168.1.42", "10.0.0.5", "172.16.0.9", "127.0.0.1")) {
            assertTrue(Lan.isLanAddress(host), host)
        }
        // Tailscale's range, both ends; the internet; IPv6; and what an engine reports when it
        // does not know. None may pass.
        for (host in listOf("100.64.0.1", "100.127.255.254", "8.8.8.8", "172.32.0.1", "::1", "unknown", "")) {
            assertFalse(Lan.isLanAddress(host), host)
        }
    }

    @Test
    fun aViewerOpensOnlyLocalHosts() {
        for (host in listOf("192.168.1.42", "nursery.local", "Nursery.local.", "localhost")) {
            assertTrue(Lan.isLocalHost(host), host)
        }
        for (host in listOf(
            "nursery.tailnet.ts.net", "100.101.5.9", "example.com", "192.168.1.42.example.com",
            "nursery.local.example.com", ".local", "nursery", "",
        )) {
            assertFalse(Lan.isLocalHost(host), host)
        }
    }

    @Test
    fun readsTheAddressOutOfAnAppleSocketAddress() {
        val ipv4 = byteArrayOf(16, 2, 0xBA.toByte(), 0xCD.toByte(), 192.toByte(), 168.toByte(), 1, 15) + ByteArray(8)
        assertEquals("192.168.1.15", Lan.ipv4Of(ipv4))
        // IPv6, and something cut short.
        assertEquals(null, Lan.ipv4Of(byteArrayOf(28, 30) + ByteArray(26)))
        assertEquals(null, Lan.ipv4Of(byteArrayOf(16, 2, 0)))
    }
}
