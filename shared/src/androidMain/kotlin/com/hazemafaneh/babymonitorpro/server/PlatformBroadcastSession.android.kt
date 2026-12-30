package com.hazemafaneh.babymonitorpro.server

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.hazemafaneh.babymonitorpro.core.AndroidPlatformContext

actual object PlatformBroadcastSession {

    actual fun begin(deviceName: String) {
        val context = AndroidPlatformContext.applicationContext ?: return
        // From Android 14 a camera/microphone service holding neither permission is refused, and
        // the refusal lands after the start has been promised — which ends the process. There
        // is nothing to protect in that case anyway: it is the test pattern that is running.
        val capturing = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!capturing) return
        val intent = Intent(context, BroadcastService::class.java).apply {
            action = BroadcastService.ACTION_START
            putExtra(BroadcastService.EXTRA_DEVICE_NAME, deviceName)
        }
        BroadcastService.gate.start(context, intent)
    }

    actual fun end() {
        val context = AndroidPlatformContext.applicationContext ?: return
        BroadcastService.gate.stop(context)
    }
}
