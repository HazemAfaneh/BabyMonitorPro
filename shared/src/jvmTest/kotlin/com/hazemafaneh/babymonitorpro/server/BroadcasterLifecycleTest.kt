package com.hazemafaneh.babymonitorpro.server

import com.hazemafaneh.babymonitorpro.client.ViewerClient
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.protocol.ControlMessage
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Starting, restarting and stopping — the paths a night-long broadcast goes through. */
class BroadcasterLifecycleTest {

    private val broadcaster = KtorBroadcaster()

    @AfterTest
    fun tearDown() = runBlocking { broadcaster.stop() }

    @Test
    fun aTakenPortIsReportedAndNothingIsLeftRunning() = runBlocking {
        ServerSocket(PORT_TAKEN).use {
            broadcaster.start(config(PORT_TAKEN))
            val state = withTimeout(TIMEOUT) { broadcaster.state.first { it.portUnavailable } }
            assertFalse(state.running)
        }
        // And the way out works once there is a free port to go to.
        broadcaster.retryOnPort(PORT_TAKEN + 1)
        withTimeout(TIMEOUT) { broadcaster.state.first { it.running } }
        Unit
    }

    @Test
    fun overlappingStartsLeaveOneWorkingBroadcast() = runBlocking {
        (0 until 4).map { i ->
            async { broadcaster.start(config(PORT_OVERLAP).copy(deviceName = "Camera $i")) }
        }.awaitAll()

        // Longer than the port check allows itself, so a leftover one would have fired.
        delay(6_000)
        assertTrue(broadcaster.state.value.running)
        assertEquals(broadcaster.activeConfig?.deviceName, client(PORT_OVERLAP).use { it.fetchInfo() }.deviceName)
    }

    @Test
    fun aRemoteRestartKeepsTheThresholdsAndIgnoresNonsense() = runBlocking {
        broadcaster.start(config(PORT_REMOTE))
        val viewer = client(PORT_REMOTE)
        val outgoing = MutableSharedFlow<ControlMessage>(extraBufferCapacity = 8)
        val socket = launch { runCatching { viewer.control(outgoing).collect { } } }
        try {
            withTimeout(TIMEOUT) { broadcaster.state.first { it.viewerCount == 1 } }
            outgoing.subscriptionCount.first { it > 0 }

            // Would divide by zero in the capture loop if it were believed.
            outgoing.emit(
                ControlMessage.SetCameraSettings(
                    motionSensitivity = 80,
                    frameRate = 0,
                    videoWidth = 7,
                    videoHeight = 7,
                    deviceName = "Nap room\n",
                ),
            )
            withTimeout(TIMEOUT) {
                while (broadcaster.activeConfig?.deviceName != "Nap room") delay(50)
                broadcaster.state.first { it.running && it.motionSensitivity == 80 }
            }
            val active = broadcaster.activeConfig!!
            assertEquals(4, active.capture.fps)
            assertEquals(720, active.capture.height)
            assertEquals(80, active.motionSensitivity)
        } finally {
            socket.cancel()
            viewer.close()
        }
    }

    @Test
    fun viewersComingAndGoingAreCountedAndDoNotDisturbTheCamera() = runBlocking {
        broadcaster.start(config(PORT_VIEWERS))
        repeat(5) {
            val viewer = client(PORT_VIEWERS)
            val socket = launch { runCatching { viewer.control().collect { } } }
            withTimeout(TIMEOUT) { broadcaster.state.first { it.viewerCount == 1 } }
            socket.cancel()
            viewer.close()
            withTimeout(TIMEOUT) { broadcaster.state.first { it.viewerCount == 0 } }
        }
        assertEquals("Nursery test", client(PORT_VIEWERS).use { it.fetchInfo() }.deviceName)
    }

    private fun client(port: Int) = ViewerClient(CameraEndpoint("t", "127.0.0.1", port))

    private inline fun <T> ViewerClient.use(block: (ViewerClient) -> T): T =
        try { block(this) } finally { close() }

    private fun config(port: Int) =
        BroadcastConfig(deviceName = "Nursery test", port = port, useSyntheticVideo = true)

    private companion object {
        const val PORT_TAKEN = 18_200
        const val PORT_OVERLAP = 18_210
        const val PORT_REMOTE = 18_220
        const val PORT_VIEWERS = 18_230
        const val TIMEOUT = 15_000L
    }
}
