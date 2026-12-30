package com.hazemafaneh.babymonitorpro.ui.layout

import androidx.compose.material3.adaptive.allHorizontalHingeBounds
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.separatingVerticalHingeBounds
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A strip of the window that content should keep off, measured from its leading edge. */
data class Crease(val start: Dp, val end: Dp)

/**
 * How the device is folded, where it folds at all.
 *
 * [standing] is a phone half folded on a table: the picture belongs on the half that faces the
 * parent and the controls on the half that lies flat. [book] is one held half open like a book,
 * where two panes should meet at the hinge and not somewhere beside it. Both are null when the
 * device is flat, because then the hinge is only a line on the glass.
 */
data class Fold(val standing: Crease? = null, val book: Crease? = null)

@Composable
fun rememberFold(): Fold {
    val posture = currentWindowAdaptiveInfo().windowPosture
    val density = LocalDensity.current
    return with(density) {
        Fold(
            standing = posture.allHorizontalHingeBounds.firstOrNull()
                ?.takeIf { posture.isTabletop }
                ?.let { Crease(it.top.toDp(), it.bottom.toDp()) },
            book = posture.separatingVerticalHingeBounds.firstOrNull()
                // A hinge at the very edge separates nothing.
                ?.takeIf { it.left > 0f }
                ?.let { Crease(it.left.toDp(), it.right.toDp()) },
        )
    }
}

/** Where two panes go: the first one's width, and the space between them. */
data class Split(val first: Dp, val gap: Dp)

/**
 * The camera list beside the picture, or null where the picture should have the window.
 *
 * Height counts as well as width. A phone on its side is as wide as a small tablet and has no
 * height to spare, and turning it sideways is how a parent asks for a bigger picture.
 */
fun listSplit(width: Dp, height: Dp, fold: Fold): Split? = when {
    fold.standing != null || height < MIN_TWO_PANE_HEIGHT -> null
    fold.book != null -> Split(fold.book.start, fold.book.end - fold.book.start)
    width < MEDIUM_BREAKPOINT -> null
    width < EXPANDED_BREAKPOINT -> Split(NARROW_LIST, 0.dp)
    else -> Split(WIDE_LIST, 0.dp)
}

/** The camera beside its settings, or null where each needs the window to itself. */
fun settingsSplit(width: Dp, height: Dp, fold: Fold): Split? = when {
    fold.standing != null || height < MIN_TWO_PANE_HEIGHT -> null
    fold.book != null -> Split(fold.book.start, fold.book.end - fold.book.start)
    // Each half has to be at least a phone wide: both screens were drawn for one.
    width < SETTINGS_BREAKPOINT -> null
    else -> Split(width / 2, 0.dp)
}

internal val MIN_TWO_PANE_HEIGHT = 480.dp
private val SETTINGS_BREAKPOINT = 720.dp
private val NARROW_LIST = 280.dp
private val WIDE_LIST = 340.dp
