package com.hazemafaneh.babymonitorpro.watch

import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.server.BroadcastConfig
import com.hazemafaneh.babymonitorpro.server.KtorBroadcaster
import com.hazemafaneh.babymonitorpro.store.AppSettings
import com.hazemafaneh.babymonitorpro.store.KeyValueStore
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** The connection must follow the camera being watched, and nothing else. */
class WatchHolderTest {

    private val broadcaster = KtorBroadcaster()
    private val holder = WatchHolder()
    private val settings = AppSettings(MemoryStore())

    @AfterTest
    fun tearDown() = runBlocking {
        holder.close()
        broadcaster.stop()
    }

    @Test
    fun oneConnectionPerCameraAndNoneOnceClosed() = runBlocking {
        broadcaster.start(BroadcastConfig(deviceName = "Cot", port = PORT, useSyntheticVideo = true))
        val cot = CameraEndpoint("127.0.0.1", "127.0.0.1", PORT)
        holder.open(cot, settings)
        val first = holder.session!!
        withTimeout(TIMEOUT) { while (first.cameraStatus?.deviceName != "Cot") delay(50) }

        // An alert tapped while already watching: same connection, now with the sound on.
        assertFalse(first.audioOn)
        holder.open(cot.copy(name = "Cot"), settings, listen = true)
        assertSame(first, holder.session)
        assertTrue(first.audioOn)
        withTimeout(TIMEOUT) { broadcaster.state.first { it.viewerCount == 1 } }

        // Another camera ends the first one's connection rather than adding to it.
        holder.open(CameraEndpoint("Gone", "127.0.0.1", PORT + 1), settings)
        assertNotSame(first, holder.session)
        withTimeout(TIMEOUT) { broadcaster.state.first { it.viewerCount == 0 } }

        holder.close()
        assertNull(holder.session)
    }

    private class MemoryStore : KeyValueStore {
        private val values = mutableMapOf<String, String>()
        override fun getString(key: String) = values[key]
        override fun putString(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    private companion object {
        const val PORT = 48_731
        const val TIMEOUT = 20_000L
    }
}
