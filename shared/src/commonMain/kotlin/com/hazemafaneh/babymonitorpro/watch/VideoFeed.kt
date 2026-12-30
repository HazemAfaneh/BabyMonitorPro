package com.hazemafaneh.babymonitorpro.watch

import com.hazemafaneh.babymonitorpro.client.ViewerClient
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.core.nowMillis
import com.hazemafaneh.babymonitorpro.ui.video.VideoStatus
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Connection, retry and stall detection for the MJPEG stream, with no opinion about how the
 * picture is drawn — or, for a moment, about whether anything is there to draw it.
 *
 * Owned by the session rather than by the view. Folding the device can replace the view, and
 * the stream used to go with it: a new connection and a black rectangle for every fold. Now the
 * next view is [attach]ed to the stream that is already running.
 *
 * Not used in the browser, whose `<img>` fetches the stream by itself.
 */
class VideoFeed(private val endpoint: CameraEndpoint) {

    private val screen = MutableStateFlow<(suspend (ByteArray) -> Boolean)?>(null)
    private var last: ByteArray? = null

    /**
     * Draws every frame with [render] until cancelled, starting with the latest one so that a
     * replaced view is not blank while it waits.
     *
     * [render] returns whether the frame produced a picture. It is suspending on purpose:
     * decoding is the expensive part of this pipeline and must not happen on the caller's
     * thread, which is the UI thread.
     */
    suspend fun attach(render: suspend (ByteArray) -> Boolean) {
        last?.let { render(it) }
        screen.value = render
        try {
            awaitCancellation()
        } finally {
            // The next view may already have taken over.
            screen.compareAndSet(render, null)
        }
    }

    private suspend fun draw(jpeg: ByteArray): Boolean {
        last = jpeg
        return screen.filterNotNull().first()(jpeg)
    }

    /** Keeps the stream coming until cancelled. */
    suspend fun run(
        maxFps: Int?,
        onStatus: (VideoStatus) -> Unit,
        onError: (String?) -> Unit,
    ) {
        val client = ViewerClient(endpoint)
        try {
            var attempt = 0
            // Consecutive ones only. Counted over the whole night, a handful of blinks left every
            // later one waiting out the longest delay.
            var failures = 0
            while (true) {
                onStatus(if (attempt == 0) VideoStatus.CONNECTING else VideoStatus.RECONNECTING)
                val outcome = runCatching {
                    // A connection that opens and then delivers nothing is the worst case: no
                    // exception ever arrives, so without this watchdog the screen stays black
                    // forever. Anything that stalls is treated as dead and retried.
                    var lastDrawnAt = nowMillis()
                    var received = 0
                    var drawn = 0
                    coroutineScope {
                        val watchdog = launch {
                            while (true) {
                                delay(STALL_CHECK_MILLIS)
                                if (nowMillis() - lastDrawnAt <= STALL_TIMEOUT_MILLIS) continue
                                // Bytes arriving but nothing drawing is a different failure from
                                // nothing arriving at all, and the two need different answers.
                                throw if (received > 0 && drawn == 0) {
                                    UndecodableStreamException(received)
                                } else {
                                    StalledStreamException()
                                }
                            }
                        }
                        client.streamFrames(maxFps).collect { jpeg ->
                            received++
                            if (draw(jpeg)) {
                                drawn++
                                lastDrawnAt = nowMillis()
                                // Live from the second frame. The camera greets every connection
                                // with the last frame it has, however old, so one frame proves
                                // only that the camera answered and not that it can still see.
                                if (drawn < 2) return@collect
                                failures = 0
                                onStatus(VideoStatus.LIVE)
                                onError(null)
                                    }
                        }
                        watchdog.cancel()
                    }
                }
                // Closing the session cancels this; that is not a connection failure.
                //
                // Asked of this coroutine rather than read off the exception: a socket torn down
                // underneath a read can surface as a CancellationException too, and rethrowing
                // that ended the loop — a picture that never came back, with no error to show.
                currentCoroutineContext().ensureActive()

                if (outcome.isFailure) {
                    val cause = outcome.exceptionOrNull()
                    onStatus(
                        when {
                            // The connection is up and the camera is answering; it is the
                            // pictures that stopped. Reported apart from a dead connection so
                            // the parent is not sent to check their WiFi over a working one.
                            cause is StalledStreamException ||
                                cause is UndecodableStreamException -> VideoStatus.NO_PICTURE
                            else -> VideoStatus.FAILED
                        },
                    )
                    onError(cause?.message ?: cause?.toString() ?: "Unknown error")
                }
                attempt++
                failures++
                // Backed off, rather than a flat two seconds every time.
                //
                // Most reconnects are a blink — a dropped frame boundary, a phone switching
                // access point — and a fixed two-second wait turned every one of them into two
                // seconds of stale picture. The first retry is now almost immediate, and only a
                // camera that keeps refusing earns the longer waits, which is the case where
                // hammering it helps nobody.
                delay(reconnectDelay(failures))
            }
        } finally {
            client.close()
        }
    }
}

internal class StalledStreamException : Exception(
    "Connected, but the nursery device sent no video. Check the camera screen is still open there.",
)

internal class UndecodableStreamException(received: Int) : Exception(
    "Received $received frames from the nursery device, but none could be decoded.",
)

/** 250ms, 500, 1000, 2000, then a flat 3s ceiling. */
private fun reconnectDelay(failures: Int): Long {
    val backoff = FIRST_RECONNECT_MILLIS shl (failures - 1).coerceIn(0, 4)
    return backoff.coerceAtMost(MAX_RECONNECT_MILLIS)
}

private const val FIRST_RECONNECT_MILLIS = 250L
private const val MAX_RECONNECT_MILLIS = 3000L
private const val STALL_CHECK_MILLIS = 1000L
private const val STALL_TIMEOUT_MILLIS = 8000L
