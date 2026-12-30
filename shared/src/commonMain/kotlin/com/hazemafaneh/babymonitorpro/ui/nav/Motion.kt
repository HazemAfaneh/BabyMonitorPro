package com.hazemafaneh.babymonitorpro.ui.nav

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.RectangleShape
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.core.Role

/** Null where nothing should move between screens. */
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }

/** What stays put, as far as the eye is concerned, while the screen around it changes. */
sealed interface Shared {
    /** A role's card on the home screen, and the screen it opens. */
    data class RoleScreen(val role: Role) : Shared

    /** A camera's mark and name, in the list and on the live view. */
    data class CameraMark(val id: String) : Shared
    data class CameraName(val id: String) : Shared
}

fun CameraEndpoint.sharedMark(): Shared = Shared.CameraMark(id)
fun CameraEndpoint.sharedName(): Shared = Shared.CameraName(id)

@Composable
fun Modifier.shared(key: Shared, shape: Shape = RectangleShape): Modifier {
    val scope = LocalSharedScope.current ?: return this
    val screen = LocalNavAnimatedContentScope.current
    return with(scope) {
        this@shared.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = screen,
            enter = fadeIn(tween(SCREEN_MILLIS)),
            exit = fadeOut(tween(SCREEN_MILLIS)),
            boundsTransform = { _, _ -> tween(SCREEN_MILLIS) },
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

/** A fade under whatever is [shared]; a cut when somebody is in a hurry. */
fun screenChange(still: Boolean): ContentTransform =
    if (still) {
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        fadeIn(tween(SCREEN_MILLIS)) togetherWith fadeOut(tween(SCREEN_MILLIS))
    }

private const val SCREEN_MILLIS = 300
