package com.hazemafaneh.babymonitorpro.ui.nav

import androidx.navigation3.runtime.NavKey
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class ScreenTest {

    private val nursery = Screen.Live(CameraEndpoint("Nursery", "192.168.1.5"))
    private val playroom = Screen.Live(CameraEndpoint("Playroom", "192.168.1.6"))

    @Test
    fun openingTheSameScreenTwiceAddsItOnce() {
        val stack = mutableListOf<NavKey>(Screen.Home)
        stack.open(Screen.Find)
        stack.open(Screen.Find)
        assertEquals(listOf<NavKey>(Screen.Home, Screen.Find), stack)
    }

    @Test
    fun oneLiveViewReplacesAnother() {
        val stack = mutableListOf<NavKey>(Screen.Home, Screen.Find, nursery)
        stack.open(playroom)
        assertEquals(listOf<NavKey>(Screen.Home, Screen.Find, playroom), stack)
    }

    @Test
    fun theSameCameraUnderAnotherNameIsLeftAlone() {
        // What an alert does: it knows the address, and calls the camera by it.
        val stack = mutableListOf<NavKey>(Screen.Home, nursery)
        stack.open(Screen.Live(CameraEndpoint("192.168.1.5", "192.168.1.5")))
        assertEquals(listOf<NavKey>(Screen.Home, nursery), stack)
    }

    @Test
    fun leavingTwiceStillEndsUpHome() {
        val stack = mutableListOf<NavKey>(Screen.Home, Screen.Find)
        stack.leave(Screen.Find)
        stack.leave(Screen.Find)
        stack.leave(Screen.Home)
        assertEquals(listOf<NavKey>(Screen.Home), stack)
    }

    @Test
    fun everyScreenCanBeSavedAndRestored() {
        val json = Json { serializersModule = screenState.serializersModule }
        val serializer = ListSerializer(PolymorphicSerializer(NavKey::class))
        val stack = listOf<NavKey>(Screen.Home, Screen.Camera, Screen.CameraSettings, Screen.Find, nursery)
        assertEquals(stack, json.decodeFromString(serializer, json.encodeToString(serializer, stack)))
    }
}
