package com.hazemafaneh.babymonitorpro.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import com.hazemafaneh.babymonitorpro.ui.nav.MOVE_MILLIS
import com.hazemafaneh.babymonitorpro.ui.nav.SETTLE
import com.hazemafaneh.babymonitorpro.ui.theme.isStill
import kotlin.math.ceil

/**
 * A row of pills with one of them chosen, where choosing another slides the highlight over.
 *
 * The pills are drawn by the row and not by each pill, which is what lets the highlight be
 * somewhere between two of them. Put [strip] on the row and [pill] on each child; the children
 * bring their label and nothing behind it.
 */
class SlidingPills internal constructor(private val at: State<Float>) {
    private val places = mutableStateMapOf<Int, Rect>()

    fun pill(index: Int): Modifier = Modifier.onPlaced { places[index] = it.boundsInParent() }

    fun strip(): Modifier = Modifier.composed {
        val scheme = MaterialTheme.colorScheme
        drawBehind {
            for (place in places.values) drawPill(place, scheme.surface, scheme.outlineVariant)
            // Nothing chosen: a stored value that is no longer among the options.
            val highlight = at.value
            if (highlight < 0f) return@drawBehind
            val from = places[highlight.toInt()] ?: return@drawBehind
            val to = places[ceil(highlight).toInt()] ?: return@drawBehind
            drawPill(lerp(from, to, highlight % 1f), scheme.secondaryContainer, scheme.secondary)
        }
    }

    private fun DrawScope.drawPill(place: Rect, fill: Color, line: Color) {
        val stroke = BORDER.toPx()
        val radius = CornerRadius(place.height / 2)
        drawRoundRect(fill, place.topLeft, place.size, radius)
        drawRoundRect(
            line,
            place.topLeft + Offset(stroke / 2, stroke / 2),
            Size(place.width - stroke, place.height - stroke),
            radius,
            Stroke(stroke),
        )
    }
}

/** [selected] is an index, or -1 for none. */
@Composable
fun rememberSlidingPills(selected: Int): SlidingPills {
    // Which pill, rather than where: measured positions can then change without it chasing them.
    val at = animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = if (isStill() || selected < 0) snap() else tween(MOVE_MILLIS, easing = SETTLE),
    )
    return remember(at) { SlidingPills(at) }
}

private val BORDER = 1.5.dp
