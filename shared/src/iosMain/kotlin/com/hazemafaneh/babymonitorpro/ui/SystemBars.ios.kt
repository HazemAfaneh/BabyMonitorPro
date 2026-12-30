package com.hazemafaneh.babymonitorpro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow

/** The default status bar follows the window's style, so setting that is enough. */
@Composable
actual fun SystemBars(darkIcons: Boolean) {
    LaunchedEffect(darkIcons) {
        val style = if (darkIcons) {
            UIUserInterfaceStyle.UIUserInterfaceStyleLight
        } else {
            UIUserInterfaceStyle.UIUserInterfaceStyleDark
        }
        UIApplication.sharedApplication.windows.forEach {
            (it as? UIWindow)?.overrideUserInterfaceStyle = style
        }
    }
}
