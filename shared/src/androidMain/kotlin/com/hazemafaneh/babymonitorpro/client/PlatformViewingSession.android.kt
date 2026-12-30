package com.hazemafaneh.babymonitorpro.client

import android.content.Intent
import com.hazemafaneh.babymonitorpro.core.AndroidPlatformContext

actual object PlatformViewingSession {

    actual fun begin(cameraName: String) {
        val context = AndroidPlatformContext.applicationContext ?: return
        val intent = Intent(context, ViewingService::class.java).apply {
            action = ViewingService.ACTION_START
            putExtra(ViewingService.EXTRA_CAMERA_NAME, cameraName)
        }
        ViewingService.gate.start(context, intent)
    }

    actual fun end() {
        val context = AndroidPlatformContext.applicationContext ?: return
        ViewingService.gate.stop(context)
    }
}
