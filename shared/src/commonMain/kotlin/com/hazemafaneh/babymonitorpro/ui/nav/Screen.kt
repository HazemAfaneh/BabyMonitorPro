package com.hazemafaneh.babymonitorpro.ui.nav

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** Every place in the app, and what it needs to be shown. */
@Serializable
sealed interface Screen : NavKey {

    @Serializable
    data object Home : Screen

    @Serializable
    data object Camera : Screen

    /**
     * Its own destination rather than a tab inside [Camera], so the system back button returns
     * to Confirm & Pair. As a tab, back would leave camera mode entirely — which is the last
     * thing a parent wants after adjusting a setting.
     */
    @Serializable
    data object CameraSettings : Screen

    @Serializable
    data object Find : Screen

    @Serializable
    data class Live(val endpoint: CameraEndpoint) : Screen
}

/** Named one by one, because only the JVM can find serializers by reflection. */
val screenState = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(Screen.Home::class)
            subclass(Screen.Camera::class)
            subclass(Screen.CameraSettings::class)
            subclass(Screen.Find::class)
            subclass(Screen.Live::class)
        }
    }
}

/**
 * Opens [screen] on top, once. A second tap while the first is still animating changes nothing,
 * and one live view replaces another: two on the stack would be two video streams off one
 * camera, drawn over each other.
 */
fun MutableList<NavKey>.open(screen: Screen) {
    val top = lastOrNull()
    when {
        top == screen -> Unit
        top is Screen.Live && screen is Screen.Live ->
            // The same camera under another name is still the same camera.
            if (top.endpoint.id != screen.endpoint.id) set(lastIndex, screen)
        else -> add(screen)
    }
}

/**
 * Leaves [screen], if it is the one on top. A double tap on Back would otherwise pop twice, and
 * the second one takes the home screen with it, leaving a blank window and no way out.
 */
fun MutableList<NavKey>.leave(screen: Screen) {
    if (size > 1 && lastOrNull() == screen) removeAt(lastIndex)
}
