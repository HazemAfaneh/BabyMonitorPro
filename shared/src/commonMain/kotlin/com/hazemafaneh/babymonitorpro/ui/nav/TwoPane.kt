package com.hazemafaneh.babymonitorpro.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
        val (first, second) = entries.takeLast(2).takeIf { it.size == 2 } ?: return null
        val split = when (Pane.of(first) to Pane.of(second)) {
            Pane.CAMERA_LIST to Pane.PICTURE -> list
            Pane.CAMERA to Pane.SETTINGS -> settings
            else -> null
        } ?: return null
        return TwoPaneScene(first, second, entries.dropLast(1), split, window)
    }
}

private data class TwoPaneScene(
    val first: NavEntry<NavKey>,
    val second: NavEntry<NavKey>,
    override val previousEntries: List<NavEntry<NavKey>>,
    val split: Split,
    val window: DpSize,
) : Scene<NavKey> {
    // The first screen's, so choosing another camera changes the picture and leaves the list be.
    override val key: Any = "beside ${first.contentKey}"
    override val entries = listOf(first, second)
    override val content: @Composable () -> Unit = {
        // Not safeDrawing: that includes the keyboard, and typing an address into the list
        // should not squash the picture beside it.
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            PaneBox(
                width = split.first,
                modifier = Modifier
                    .width(split.first)
                    .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End)),
            ) {
                // The row a camera was opened from is still here, so nothing flies out of it.
                CompositionLocalProvider(LocalSharedScope provides null) { first.Content() }
            }
            Spacer(Modifier.width(split.gap))
            val rest = window.width - split.first - split.gap
            if (Pane.of(second) == Pane.PICTURE) {
                // A framed picture rather than a black half-window: the clock and the battery
                // stay readable above it.
                PaneBox(
                    width = rest - Space.sm,
                    modifier = Modifier
                        .weight(1f)
                        .windowInsetsPadding(
                            bars.only(
                                WindowInsetsSides.Vertical + WindowInsetsSides.End,
                            ),
                        )
                        .consumeWindowInsets(WindowInsets.safeDrawing)
                        .padding(end = Space.sm, top = Space.xs, bottom = Space.sm)
                        .clip(MaterialTheme.shapes.extraLarge),
                ) { second.Content() }
            } else {
                PaneBox(
                    width = rest,
                    modifier = Modifier
                        .weight(1f)
                        .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)),
                ) { second.Content() }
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
