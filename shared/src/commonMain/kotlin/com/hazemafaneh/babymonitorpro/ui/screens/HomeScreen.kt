package com.hazemafaneh.babymonitorpro.ui.screens

import com.hazemafaneh.babymonitorpro.ui.layout.windowWidth
import androidx.compose.ui.platform.LocalDensity
import com.hazemafaneh.babymonitorpro.ui.theme.isStill
import com.hazemafaneh.babymonitorpro.ui.components.rememberSlidingPills
import com.hazemafaneh.babymonitorpro.ui.nav.screenChange
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazemafaneh.babymonitorpro.core.Role
import com.hazemafaneh.babymonitorpro.ui.components.initialFocus
import com.hazemafaneh.babymonitorpro.ui.components.pressable
import com.hazemafaneh.babymonitorpro.ui.icons.BmpIcons
import com.hazemafaneh.babymonitorpro.ui.layout.gutter
import com.hazemafaneh.babymonitorpro.ui.layout.rememberWindowClass
import com.hazemafaneh.babymonitorpro.ui.layout.tvOverscan
import com.hazemafaneh.babymonitorpro.ui.theme.Space
import com.hazemafaneh.babymonitorpro.ui.theme.Touch

/** The three things the home screen holds. */
private enum class HomeTab(val label: String, val icon: ImageVector) {
    MONITOR("Monitor", BmpIcons.House),
    SETTINGS("Settings", BmpIcons.Sliders),

    /**
     * Last, and narrower than the other two.
     *
     * It is the tab nobody opens twice, so it neither leads the strip nor takes an equal
     * share of a 393pt phone's width from the two that do.
     */
    ABOUT("About", BmpIcons.Baby),
}

/**
 * Where the app opens: pick a role, or change how it behaves.
 *
 * Settings is a tab here rather than a destination behind the camera screen because that is
 * where it was unreachable from. A device used only for watching never opens the camera
 * screen, so until now it had no route to any setting at all — including the three that only
 * matter to a watching device. A tab is also the shape a television needs: two stops on a
 * horizontal D-pad path, both visible without pressing anything.
 *
 * The selected tab survives configuration changes but is not persisted. A parent who left the
 * app on Settings yesterday is opening it tonight to watch the baby.
 */
@Composable
fun HomeScreen(
    lastRole: Role?,
    night: Boolean,
    onNightChanged: (Boolean) -> Unit,
    onPick: (Role) -> Unit,
    onStop: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.MONITOR) }
    val window = rememberWindowClass()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val pills = rememberSlidingPills(selected = tab.ordinal)
        // The words matter more than the glyphs. With large text on a small phone there is not
        // room for both, and the labels were cut to "Monito" and "Settin".
        val room = (windowWidth() - window.gutter() * 2 - Space.xs * 2) / HomeTab.entries.size
        val withIcons = room >= TAB_ICON + Space.xs * 3 + with(LocalDensity.current) { TAB_LONGEST.toDp() }
        Row(
            Modifier
                // Not the bottom: that is the navigation bar's height, and taken here it opened
                // a gap that size between the tabs and the screen under them.
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                )
                .padding(horizontal = window.gutter())
                .padding(top = tvOverscan() + Space.sm, bottom = Space.xs)
                .fillMaxWidth()
                .then(pills.strip()),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            for (entry in HomeTab.entries) {
                TabPill(
                    tab = entry,
                    selected = tab == entry,
                    withIcon = withIcons,
                    onSelect = { tab = entry },
                    // An equal share of the row each, capped so they do not stretch into
                    // three banners on a desktop window. Fixed minimum widths were what broke
                    // when the third tab arrived: 3 × 132dp plus the gaps does not fit a
                    // 393pt phone, so the strip overflowed and About set its label one letter
                    // per line off the right-hand edge.
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = TAB_MAX_WIDTH)
                        .then(pills.pill(entry.ordinal))
                        // The remote lands on the tab strip, not inside the content: it is
                        // the top of the screen's focus path, and every other target is one
                        // press down from it.
                        .then(
                            if (entry == HomeTab.MONITOR) Modifier.initialFocus() else Modifier,
                        ),
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .safeDrawingPadding(),
        ) {
            val still = isStill()
            AnimatedContent(
                targetState = tab,
                transitionSpec = { screenChange(still) },
                modifier = Modifier.fillMaxSize(),
            ) { shown -> when (shown) {
                HomeTab.MONITOR -> RolePickerScreen(lastRole = lastRole, onPick = onPick)
                HomeTab.SETTINGS -> SettingsScreen(
                    night = night,
                    onNightChanged = onNightChanged,
                    // A tab has nothing to go back to; the camera screen's copy still does.
                    onBack = null,
                    onStop = onStop,
                )

                HomeTab.ABOUT -> AboutScreen()
            } }
        }
    }
}

/**
 * One tab.
 *
 * A pill rather than an underlined Material tab, for the same reason the rest of the app uses
 * pills: an underline is two pixels of state on a screen read from three metres away, and the
 * focus ring the remote draws needs a shape to follow.
 */
@Composable
private fun TabPill(
    tab: HomeTab,
    selected: Boolean,
    withIcon: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val content by animateColorAsState(
        if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
    )
    Surface(
        modifier = modifier
            .heightIn(min = Touch.min)
            .pressable(
                onClick = onSelect,
                role = androidx.compose.ui.semantics.Role.Tab,
                focusShape = MaterialTheme.shapes.extraLarge,
            ),
        shape = MaterialTheme.shapes.extraLarge,
        // Drawn by the strip.
        color = Color.Transparent,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.xs, vertical = TAB_V_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (withIcon) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(TAB_ICON),
                )
                Spacer(Modifier.width(Space.xs))
            }
            Text(
                text = tab.label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = TAB_TEXT),
                fontWeight = FontWeight.Bold,
                color = content,
                // A tab label never wraps. That is the whole of the bug above.
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** Wide enough for the longest label and its glyph; past that the pill is just a banner. */
private val TAB_MAX_WIDTH = 200.dp
private val TAB_V_PADDING = 10.dp
private val TAB_ICON = 18.dp

/** How wide "Settings" is, in text units so that it grows with the text. */
private val TAB_LONGEST = 60.sp
private val TAB_TEXT = 14.sp
