package com.hazemafaneh.babymonitorpro.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hazemafaneh.babymonitorpro.ui.nav.MOVE_MILLIS
import com.hazemafaneh.babymonitorpro.ui.nav.SETTLE
import com.hazemafaneh.babymonitorpro.ui.theme.Space
import com.hazemafaneh.babymonitorpro.ui.theme.Touch
import com.hazemafaneh.babymonitorpro.ui.theme.isStill

/**
 * A few answers to one question, all of them visible.
 *
 * Goes on to a second line when there is no room for one. In a plain row the last answer got
 * whatever width was left, which on a small phone with large text was a few pixels.
 */
@Composable
fun <T> PillChoices(
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** Marks the first pill as its screen's landing place for the remote. */
    anchorFirst: Boolean = false,
) {
    val pills = rememberSlidingPills(selected = options.indexOfFirst { it.second == selected })
    FlowRow(
        modifier = modifier.then(pills.strip()),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        for ((index, option) in options.withIndex()) {
            val (label, value) = option
            Surface(
                modifier = pills.pill(index)
                    .heightIn(min = Touch.min)
                    .then(if (anchorFirst && index == 0) Modifier.initialFocus() else Modifier)
                    .pressable(
                        onClick = { onSelect(value) },
                        role = Role.RadioButton,
                        focusShape = MaterialTheme.shapes.extraLarge,
                    ),
                shape = MaterialTheme.shapes.extraLarge,
                // Drawn by the row, see [SlidingPills].
                color = Color.Transparent,
            ) {
                Row(
                    Modifier.padding(horizontal = Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = LABEL),
                        fontWeight = FontWeight.Bold,
                        color = pillText(value == selected),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** The colour of a label on a pill, which changes as the highlight gets to it. */
@Composable
fun pillText(selected: Boolean): Color {
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        targetValue = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        animationSpec = if (isStill()) snap() else tween(MOVE_MILLIS, easing = SETTLE),
    )
    return color
}

private val LABEL = 13.sp
