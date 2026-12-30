package com.hazemafaneh.babymonitorpro.ui.nav

import androidx.compose.ui.layout.approachLayout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.unit.lerp
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import com.hazemafaneh.babymonitorpro.ui.layout.LocalPaneSize
import com.hazemafaneh.babymonitorpro.ui.layout.Split
import com.hazemafaneh.babymonitorpro.ui.theme.Space

/** Which half of which pair a screen can be. Put on an entry as metadata. */
enum class Pane {
    CAMERA_LIST, PICTURE, CAMERA, SETTINGS;

    val metadata: Map<String, Any> get() = mapOf(KEY to this)

    companion object {
        private const val KEY = "pane"
        fun of(entry: NavEntry<*>): Pane? = entry.metadata[KEY] as? Pane
    }
}

/**
 * Shows the top two screens side by side when they belong together and there is room.
 *
 * Nothing about the back stack changes: it is the same two screens a phone shows one at a time,
 * so folding the device mid-way through anything lands on the screen that was on top.
 *
 * [list] and [settings] are null when that pair does not fit.
 */
class TwoPaneStrategy(
    private val window: DpSize,
    private val list: Split?,
    private val settings: Split?,
) : SceneStrategy<NavKey> {

    override fun SceneStrategyScope<NavKey>.calculateScene(
        entries: List<NavEntry<NavKey>>,
    ): Scene<NavKey>? {
        val top = entries.lastOrNull() ?: return null
        // On its own but with room beside it: already the same scene, so that the second screen
        // moves in next to this one instead of both being replaced by a pair.
        val waiting = when (Pane.of(top)) {
            Pane.CAMERA_LIST -> list
            Pane.CAMERA -> settings
            else -> null
        }
        if (waiting != null) return TwoPaneScene(top, null, entries.dropLast(1), waiting, window)

        val under = entries.getOrNull(entries.lastIndex - 1) ?: return null
        val split = when (Pane.of(under) to Pane.of(top)) {
            Pane.CAMERA_LIST to Pane.PICTURE -> list
            Pane.CAMERA to Pane.SETTINGS -> settings
            else -> null
        } ?: return null
        return TwoPaneScene(under, top, entries.dropLast(1), split, window)
    }
}

private data class TwoPaneScene(
    val first: NavEntry<NavKey>,
    /** Null while [first] has the window to itself. */
    val second: NavEntry<NavKey>?,
    override val previousEntries: List<NavEntry<NavKey>>,
    val split: Split,
    val window: DpSize,
) : Scene<NavKey> {
    // The first screen's, so choosing another camera changes the picture and leaves the list be.
    override val key: Any = "beside ${first.contentKey}"
    override val entries = listOfNotNull(first, second)
    override val content: @Composable () -> Unit = {
        // Not safeDrawing: that includes the keyboard, and typing an address into the list
        // should not squash the picture beside it.
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val moving = LocalSharedScope.current
        // How much of the second pane's room the first one has: all of it, or none.
        val spread by animateFloatAsState(
            targetValue = if (second == null) 1f else 0f,
            animationSpec = if (moving == null) snap() else tween(MOVE_MILLIS, easing = SETTLE),
        )
        // Still shown on its way out, by which time it has left the back stack.
        var lastSecond by remember { mutableStateOf(second) }
        if (second != null) lastSecond = second
        val beside = second ?: lastSecond.takeIf { spread < 1f }
        val rest = window.width - split.first - split.gap

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            val firstWidth = if (second == null) window.width else split.first
            LookaheadScope { PaneBox(
                // Laid out for where it is going, so its contents change shape once, not all the way.
                width = firstWidth,
                modifier = Modifier
                    .then(
                        if (moving == null) {
                            Modifier
                        } else {
                            // Looking ahead, the pane is already as wide as it will be. What
                            // [movesWithRoom] is told once where to go, not a little further
                            // with every frame.
                            Modifier.approachLayout({ spread != if (second == null) 1f else 0f }) { child, limits ->
                                val now = lerp(split.first, window.width, spread).roundToPx()
                                val placed = child.measure(limits.copy(minWidth = now, maxWidth = now))
                                layout(placed.width, placed.height) { placed.place(0, 0) }
                            }
                        },
                    )
                    .width(firstWidth)
                    .then(
                        if (second == null) {
                            Modifier
                        } else {
                            Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                        },
                    ),
            ) {
                // With company, the row a camera was opened from is still here, so nothing flies
                // out of it.
                CompositionLocalProvider(
                    LocalSharedScope provides moving.takeIf { second == null },
                    LocalRoomChange provides this@LookaheadScope.takeIf { moving != null },
                ) {
                    first.Content()
                }
            } }
            if (beside != null) {
                val place = Modifier
                    .offset(x = split.first + split.gap + (window.width - split.first) * spread)
                    .requiredWidth(rest)
                CompositionLocalProvider(LocalSharedScope provides null) {
                    key(beside.contentKey) {
                        if (Pane.of(beside) == Pane.PICTURE) {
                            // A framed picture rather than a black half-window: the clock and the
                            // battery stay readable above it.
                            PaneBox(
                                width = rest - Space.sm,
                                modifier = place
                                    .windowInsetsPadding(
                                        bars.only(WindowInsetsSides.Vertical + WindowInsetsSides.End),
                                    )
                                    .consumeWindowInsets(WindowInsets.safeDrawing)
                                    .padding(end = Space.sm, top = Space.xs, bottom = Space.sm)
                                    .clip(MaterialTheme.shapes.extraLarge),
                            ) { beside.Content() }
                        } else {
                            PaneBox(
                                width = rest,
                                modifier = place.consumeWindowInsets(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Start),
                                ),
                            ) { beside.Content() }
                        }
                    }
                }
            }
        }
    }

    /** Tells the screen inside how much room it has, which is no longer the window's. */
    @Composable
    private fun PaneBox(width: Dp, modifier: Modifier, content: @Composable () -> Unit) {
        Box(modifier.fillMaxHeight()) {
            CompositionLocalProvider(LocalPaneSize provides DpSize(width, window.height)) { content() }
        }
    }
}
