package com.hazemafaneh.babymonitorpro.ui

import androidx.compose.runtime.Composable

/**
 * Keeps the clock and battery readable over whatever this app has drawn behind them.
 *
 * The app picks day or night itself, so the system's own guess is wrong whenever the two
 * disagree: on a tablet set to dark, the cream day screen had white icons on it.
 *
 * [darkIcons] is what the ground needs: true over cream, false over night or over the video.
 */
@Composable
expect fun SystemBars(darkIcons: Boolean)
