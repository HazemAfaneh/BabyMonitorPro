package com.hazemafaneh.babymonitorpro.watch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.store.AppSettings

/**
 * The one camera being watched, if any.
 *
 * A view model for the only thing a view model does that a remembered value does not: it is
 * still there after the system rebuilds the activity.
 */
class WatchHolder : ViewModel() {

    var session by mutableStateOf<WatchSession?>(null)
        private set

    /**
     * Watches [endpoint], keeping the running session if it is already on that camera. An alert
     * tapped twice must not cost the parent the connection they have.
     */
    fun open(endpoint: CameraEndpoint, settings: AppSettings, listen: Boolean = false) {
        val current = session
        if (current != null && current.endpoint.id == endpoint.id) {
            if (listen) current.listen()
            return
        }
        // Before the new one, not after: both speak for the same Lock Screen surface and the
        // same foreground service, and closing the old one second would take the new one's.
        current?.close()
        session = WatchSession(endpoint, settings, listenNow = listen).also { it.start() }
    }

    fun close() {
        session?.close()
        session = null
    }

    override fun onCleared() = close()
}
