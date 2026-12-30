package com.hazemafaneh.babymonitorpro.ui.screens

import kotlin.math.ceil
import androidx.compose.ui.geometry.lerp
import androidx.compose.animation.core.animateFloatAsState
import com.hazemafaneh.babymonitorpro.ui.nav.screenChange
import com.hazemafaneh.babymonitorpro.ui.nav.SETTLE
import com.hazemafaneh.babymonitorpro.ui.nav.MOVE_MILLIS
import com.hazemafaneh.babymonitorpro.ui.nav.LocalSharedScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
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
import androidx.compose.runtime.remember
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
    ABOUT("About", BmpIcons.Crib),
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
        // The highlight belongs to the strip rather than to a tab, which is what lets it slide.
        val still = LocalSharedScope.current == null
        val scheme = MaterialTheme.colorScheme
        val pills = remember { mutableStateMapOf<HomeTab, Rect>() }
        // Which tab, rather than where: measured positions can then change without it chasing them.
        val highlight by animateFloatAsState(
            targetValue = tab.ordinal.toFloat(),
            animationSpec = if (still) snap() else tween(MOVE_MILLIS, easing = SETTLE),
        )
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
                .drawBehind {
                    fun pill(at: Rect, fill: Color, line: Color) {
                        val stroke = TAB_BORDER.toPx()
                        val radius = CornerRadius(at.height / 2)
                        drawRoundRect(fill, at.topLeft, at.size, radius)
                        drawRoundRect(
                            line,
                            at.topLeft + Offset(stroke / 2, stroke / 2),
                            Size(at.width - stroke, at.height - stroke),
                            radius,
                            Stroke(stroke),
                        )
                    }
                    for (at in pills.values) pill(at, scheme.surface, scheme.outlineVariant)
                    val from = pills[HomeTab.entries[highlight.toInt()]]
                    val to = pills[HomeTab.entries[ceil(highlight).toInt()]]
                    if (from != null && to != null) {
                        pill(lerp(from, to, highlight % 1f), scheme.secondaryContainer, scheme.secondary)
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            for (entry in HomeTab.entries) {
                TabPill(
                    tab = entry,
                    selected = tab == entry,
                    onSelect = { tab = entry },
                    // An equal share of the row each, capped so they do not stretch into
                    // three banners on a desktop window. Fixed minimum widths were what broke
                    // when the third tab arrived: 3 × 132dp plus the gaps does not fit a
                    // 393pt phone, so the strip overflowed and About set its label one letter
                    // per line off the right-hand edge.
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = TAB_MAX_WIDTH)
                        .onPlaced { pills[entry] = it.boundsInParent() }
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
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(TAB_ICON),
            )
            Spacer(Modifier.width(Space.xs))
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
private val TAB_BORDER = 1.5.dp
private val TAB_V_PADDING = 10.dp
private val TAB_ICON = 18.dp
private val TAB_TEXT = 14.sp
