package com.hazemafaneh.babymonitorpro.core

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Starts and stops one foreground service without tripping Android's start contract.
 *
 * `startForegroundService` is a promise that the service will call `startForeground`, and the
 * system ends the whole process when it is broken. Stopping a service in the moment before it
 * has kept that promise counts as breaking it — so a parent who opened a camera and pressed
 * back at once crashed the app. A stop that arrives that early is held here, and the service
 * carries it out itself once it is allowed to.
 */
internal class ForegroundServiceGate(private val service: Class<out Service>) {

    private var starting = false
    private var stopPending = false

    @Synchronized
    fun start(context: Context, intent: Intent) {
        stopPending = false
        // Refused outright from the background on Android 12+. The app carries on without the
        // service, which is worse than having it and far better than crashing.
        starting = runCatching { ContextCompat.startForegroundService(context, intent) }
            .onFailure { Log.e(TAG, "${service.simpleName} refused; running only while open", it) }
            .isSuccess
    }

    @Synchronized
    fun stop(context: Context) {
        if (starting) stopPending = true else context.stopService(Intent(context, service))
    }

    /** From the service, once in the foreground. True when it has already been asked to stop. */
    @Synchronized
    fun onForeground(): Boolean {
        starting = false
        return stopPending.also { stopPending = false }
    }

    private companion object {
        const val TAG = "ForegroundServiceGate"
    }
}

/** Brings the running app forward, wherever it was left. For the ongoing notifications. */
internal fun openAppIntent(context: Context): PendingIntent? {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
    return PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE)
}
