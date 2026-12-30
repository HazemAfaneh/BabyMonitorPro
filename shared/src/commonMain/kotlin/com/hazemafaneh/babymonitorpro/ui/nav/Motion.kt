package com.hazemafaneh.babymonitorpro.ui.nav

import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.animation.animateBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.navigation3.scene.Scene
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.core.Role

/*
 * How one screen becomes the next.
 *
 * What was tapped turns into a part of the screen it opens: its surface, its mark and its title
 * each travel, as separate layers, to the same three things over there. Everything else gets out
 * of the way first and arrives afterwards, so no two texts are ever read through one another.
 */

/** Null where nothing should move between screens. */
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }

/** What stays put, as far as the eye is concerned, while the screen around it changes. */
sealed interface Shared {
    /** A role's card on the home screen, and the header of the screen it opens. */
    data class RoleCard(val role: Role) : Shared
    data class RoleMark(val role: Role) : Shared
    data class RoleTitle(val role: Role) : Shared

    /** A camera's row in the list, and the bar under its picture. */
    data class CameraCard(val id: String) : Shared
    data class CameraMark(val id: String) : Shared
    data class CameraName(val id: String) : Shared

    /** What this device's own camera sees. */
    data object Preview : Shared
}

fun CameraEndpoint.sharedCard(): Shared = Shared.CameraCard(id)
fun CameraEndpoint.sharedMark(): Shared = Shared.CameraMark(id)
fun CameraEndpoint.sharedName(): Shared = Shared.CameraName(id)

/**
 * Travels to wherever [key] is on the next screen.
 *
 * The arriving copy is solid from the first frame and the leaving one fades away on top of it.
 * Fading both would let the background through half way, as a blink in the middle of the move.
 *
 * [stretches] is for surfaces, which are drawn at every size on the way. Anything with content is
 * scaled instead: a title that wrapped differently at each width would shimmer. The [Shared.Preview]
 * is neither: it is cropped to whatever shape it is in, so it can be every shape between the two.
 */
@Composable
fun Modifier.shared(key: Shared, stretches: Boolean = false): Modifier {
    val scope = LocalSharedScope.current ?: return this
    val screen = LocalNavAnimatedContentScope.current
    val leaving = screen.transition.targetState != EnterExitState.Visible
    val layer = if (stretches) SURFACE_LAYER else CONTENT_LAYER
    return with(scope) {
        this@shared.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = screen,
            enter = EnterTransition.None,
            exit = fadeOut(tween(LEAVE_MILLIS)),
            boundsTransform = { _, _ -> tween(MOVE_MILLIS, easing = SETTLE) },
            resizeMode = if (stretches || key == Shared.Preview) ResizeMode.RemeasureToBounds else ResizeMode.scaleToBounds(),
            zIndexInOverlay = if (leaving) layer + ABOVE_ITS_TWIN else layer,
            clipInOverlayDuringTransition = Unclipped,
        )
    }
}

/**
 * For what sits on a [shared] surface without travelling itself. While the surface is moving it
 * is drawn over both screens, so anything left behind on its own screen would be hidden under it.
 *
 * It does not follow the surface, so it waits until the surface has arrived, and is gone
 * before the surface has got anywhere.
 */
@Composable
fun Modifier.onShared(): Modifier {
    val scope = LocalSharedScope.current ?: return this
    val screen = LocalNavAnimatedContentScope.current.transition
    val landed = screen.currentState == EnterExitState.Visible && screen.targetState == EnterExitState.Visible
    // Watches for the arrival rather than timing it: a surface whose first frame was late gets
    // there late, and this would be hanging in the air beside it.
    val alpha by animateFloatAsState(
        targetValue = if (landed) 1f else 0f,
        animationSpec = tween(if (landed) LAND_MILLIS else LIFT_MILLIS),
    )
    return with(scope) {
        this@onShared
            .renderInSharedTransitionScopeOverlay(zIndexInOverlay = CONTENT_LAYER)
            .graphicsLayer { this.alpha = alpha }
    }
}

/** Set while a screen may be given more or less room without being left. Null: nothing moves. */
val LocalRoomChange = compositionLocalOf<LookaheadScope?> { null }

/**
 * For a part of a screen that is somewhere else once another screen opens beside it: goes there,
 * at the speed the room itself changes, instead of being there from one frame to the next.
 */
@Composable
fun Modifier.movesWithRoom(): Modifier {
    val scope = LocalRoomChange.current ?: return this
    return animateBounds(scope, boundsTransform = { _, _ -> tween(MOVE_MILLIS, easing = SETTLE) })
}

/** True once this screen has finished opening, and from then on. */
@Composable
fun screenHasOpened(): Boolean {
    val screen = LocalNavAnimatedContentScope.current.transition
    var opened by remember { mutableStateOf(false) }
    if (screen.currentState == EnterExitState.Visible) opened = true
    return opened
}

/** For the rest of a screen: comes up a little as it appears. */
@Composable
fun Modifier.rises(): Modifier {
    if (LocalSharedScope.current == null) return this
    return with(LocalNavAnimatedContentScope.current) {
        this@rises.animateEnterExit(
            enter = slideInVertically(tween(MOVE_MILLIS, easing = SETTLE)) { RISE_PX },
            exit = ExitTransition.None,
        )
    }
}

/** A surface that is [shared], with [content] on it that is not part of the surface. */
@Composable
fun SharedSurface(
    key: Shared,
    color: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    border: Color = Color.Transparent,
    borderWidth: Dp = 1.5.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .shared(key, stretches = true)
                .background(color, shape)
                .border(borderWidth, border, shape),
        )
        content()
    }
}

/** Out, and then in; or a cut, when somebody is in a hurry. */
fun screenChange(still: Boolean): ContentTransform =
    if (still) EnterTransition.None togetherWith ExitTransition.None else ARRIVE togetherWith LEAVE

/** Over the old screen instead of after it: between two dark screens, a gap shows the light ground. */
fun darkToDark(): ContentTransform = fadeIn(tween(ARRIVE_MILLIS)) togetherWith ExitTransition.None

/**
 * The same screen in another layout: the device was folded, or the list beside the picture put
 * away. Fading would blank out something that never left.
 */
fun AnimatedContentTransitionScope<out Scene<*>>.staysOnScreen(): Boolean {
    val before = initialState.entries.map { it.contentKey }
    return targetState.entries.any { it.contentKey in before }
}

private object Unclipped : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path? = null
}

/** Away quickly, and a long gentle stop. */
val SETTLE = CubicBezierEasing(0.2f, 0f, 0f, 1f)
const val MOVE_MILLIS = 330
private const val LEAVE_MILLIS = 100
private const val ARRIVE_MILLIS = 220
/** A little before the last of the old screen has gone, so there is no empty moment between. */
private const val ARRIVE_DELAY_MILLIS = 75
private const val LAND_MILLIS = 100
private const val LIFT_MILLIS = 50
private const val RISE_PX = 48
val ARRIVE = fadeIn(tween(ARRIVE_MILLIS, delayMillis = ARRIVE_DELAY_MILLIS))
val LEAVE = fadeOut(tween(LEAVE_MILLIS))

private const val SURFACE_LAYER = 0f
private const val CONTENT_LAYER = 1f
private const val ABOVE_ITS_TWIN = 0.5f
