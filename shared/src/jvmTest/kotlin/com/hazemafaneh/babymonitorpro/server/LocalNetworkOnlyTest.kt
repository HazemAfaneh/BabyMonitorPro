package com.hazemafaneh.babymonitorpro.server

import com.hazemafaneh.babymonitorpro.capture.localIpv4Addresses
import com.hazemafaneh.babymonitorpro.core.Bmp
import com.hazemafaneh.babymonitorpro.core.isLinkLocalIpv4
import com.hazemafaneh.babymonitorpro.protocol.ControlMessage
import com.hazemafaneh.babymonitorpro.protocol.DeviceInfoResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A caller from outside the network gets nothing: not the picture, the sound or the name. */
class LocalNetworkOnlyTest {

    private var viewers = 0
    private val received = mutableListOf<ControlMessage>()
    private val seen = mutableListOf<String>()

    private fun server(allow: Boolean) = BroadcastServer(
        frames = MutableSharedFlow(),
        audio = MutableSharedFlow(),
        outbound = MutableSharedFlow(),
        statusProvider = { ControlMessage.Status(deviceName = "test") },
        infoProvider = { DeviceInfoResponse(deviceName = "test") },
        onViewerCountChanged = { viewers = maxOf(viewers, it) },
        onControlMessage = { received += it },
        admits = { address -> seen += address; allow },
    )

    @Test
    fun everyEndpointRefusesAnOutsider() = runBlocking {
        val server = server(allow = false)
        val client = HttpClient { install(WebSockets) }
        server.start(PORT)
        try {
            withTimeout(TIMEOUT) {
                for (path in listOf(Bmp.PATH_INFO, Bmp.PATH_STREAM, Bmp.PATH_AUDIO, Bmp.PATH_CONTROL)) {
                    assertEquals(HttpStatusCode.Forbidden, client.get("http://127.0.0.1:$PORT$path").status, path)
                }
                for (path in listOf(Bmp.PATH_AUDIO, Bmp.PATH_CONTROL)) {
                    val attempt = runCatching { client.webSocket("ws://127.0.0.1:$PORT$path") { } }
                    assertTrue(attempt.isFailure, "$path accepted a WebSocket")
                }
            }
            assertEquals(0, viewers)
            assertTrue(received.isEmpty())
        } finally {
            client.close()
            server.stop()
        }
    }

    @Test
    fun theAddressCheckedIsTheSocketsAndNotAHeader() = runBlocking {
        val server = server(allow = true)
        val client = HttpClient()
        server.start(PORT + 1)
        try {
            withTimeout(TIMEOUT) {
                client.get("http://127.0.0.1:${PORT + 1}${Bmp.PATH_INFO}") {
                    header("X-Forwarded-For", "192.168.1.5")
                    header("Forwarded", "for=192.168.1.5")
                }
            }
            assertEquals(listOf("127.0.0.1"), seen)
        } finally {
            client.close()
            server.stop()
        }
    }

    /** The real rule, over this machine's real network address rather than loopback. */
    @Test
    fun aDeviceOnTheWifiIsStillLetIn() = runBlocking {
        val address = localIpv4Addresses().firstOrNull { !isLinkLocalIpv4(it) } ?: return@runBlocking
        val broadcaster = KtorBroadcaster()
        val client = HttpClient()
        try {
            broadcaster.start(
                BroadcastConfig(deviceName = "test", port = PORT + 2, useSyntheticVideo = true),
            )
            val status = withTimeout(TIMEOUT) {
                client.get("http://$address:${PORT + 2}${Bmp.PATH_INFO}").status
            }
            assertEquals(HttpStatusCode.OK, status)
        } finally {
            client.close()
            broadcaster.stop()
        }
    }

    private companion object {
        const val PORT = 18_240
        const val TIMEOUT = 15_000L
    }
}
