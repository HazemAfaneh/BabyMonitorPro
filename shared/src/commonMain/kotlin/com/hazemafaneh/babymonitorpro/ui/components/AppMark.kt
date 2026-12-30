package com.hazemafaneh.babymonitorpro.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hazemafaneh.babymonitorpro.ui.icons.BmpIcons
import com.hazemafaneh.babymonitorpro.ui.theme.LocalBmpTints
import com.hazemafaneh.babymonitorpro.ui.theme.NightTints

/**
 * The app's icon beside its name, as it is on the home screen of the device.
 *
 * Turned down at night like everything else: at full strength it would be the brightest thing in
 * a dark room.
 */
@Composable
fun AppMark(modifier: Modifier = Modifier) {
    val night = LocalBmpTints.current === NightTints
    Image(
        imageVector = BmpIcons.AppMark,
        contentDescription = null,
        alpha = if (night) NIGHT_STRENGTH else 1f,
        modifier = modifier
            .size(PlateSize.large)
            .background(if (night) NIGHT_GROUND else GROUND, RoundedCornerShape(percent = CORNER_PERCENT)),
    )
}

private val GROUND = Color(0xFF3F4BB8)
private val NIGHT_GROUND = Color(0xFF1B2152)
private const val NIGHT_STRENGTH = 0.6f
private const val CORNER_PERCENT = 34
