package com.hazemafaneh.babymonitorpro.watch

import com.hazemafaneh.babymonitorpro.ui.video.videoRendersBehindUi
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.hazemafaneh.babymonitorpro.notify.notifyAlert
import com.hazemafaneh.babymonitorpro.audio.createAudioPlayer
import com.hazemafaneh.babymonitorpro.client.PlatformViewingSession
import com.hazemafaneh.babymonitorpro.client.ViewerClient
import com.hazemafaneh.babymonitorpro.core.AudioConfig
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.core.nowMillis
import com.hazemafaneh.babymonitorpro.detect.SoundDetector
import com.hazemafaneh.babymonitorpro.notify.AlertKind
import com.hazemafaneh.babymonitorpro.notify.CameraAlert
import com.hazemafaneh.babymonitorpro.notify.liveSessions
import com.hazemafaneh.babymonitorpro.protocol.ControlMessage
import com.hazemafaneh.babymonitorpro.store.AppSettings
import com.hazemafaneh.babymonitorpro.store.ListenOnAlert
import com.hazemafaneh.babymonitorpro.ui.screens.describe
import com.hazemafaneh.babymonitorpro.ui.video.VideoStatus
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One camera being watched: its connection, its sound and its alerts.
 *
 * Separate from the screen that shows it, because the screen is the part that comes and goes.
 * Unfolding a phone, turning a tablet or splitting the window swaps the whole layout, and while
 * all of this lived in the live view each of those was a dropped socket, a gap in the sound and
 * a few seconds in which an alert had nowhere to arrive.
 *
 * The browser's picture is the exception: an `<img>` fetches it, and the screen reports back
 * through [status] and [failure].
 *
 * Runs from [start] to [close]; [WatchHolder] decides when those are.
 */
@OptIn(FlowPreview::class)
class WatchSession(
    val endpoint: CameraEndpoint,
    private val settings: AppSettings,
    listenNow: Boolean = false,
) {
    // Not the composition's: Compose stops recomposing while the app is off the screen, which is
    // exactly when alerts matter most.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** What the picture is doing, as the video view last reported it. */
    var status by mutableStateOf(VideoStatus.CONNECTING)
    var failure by mutableStateOf<String?>(null)

    var cameraStatus by mutableStateOf<ControlMessage.Status?>(null)
        private set
    var latencyMillis by mutableStateOf<Long?>(null)
        private set
    var alert by mutableStateOf<CameraAlert?>(null)
        private set

    /**
     * The parent's standing preference, unless this was opened *by* an alert — then the app
     * heard something and sound is the reason they are here, whatever the setting says.
     */
    var audioOn by mutableStateOf(listenNow || settings.startWithSound)
        private set

    /**
     * True only while the sound is on because *an alert* turned it on. It is what lets "until
     * quiet" undo its own switch-on without ever undoing the parent's: a parent who pressed
     * Sound themselves is listening deliberately, and nothing here may mute that.
     */
    var listeningBecauseOfAlert by mutableStateOf(false)
        private set

    /**
     * Counts control reconnects. In the browser this is the only sign the camera went away and
     * came back: the picture is an <img>, which freezes on its last frame and says nothing.
     */
    var streamEpoch by mutableIntStateOf(0)
        private set

    /** What this device is hearing, as opposed to what the nursery decided was loud. */
    var heardLevel by mutableStateOf(0f)
        private set

    /**
     * In-session only, never written to disk — the no-recording promise covers alert history as
     * much as it covers video.
     */
    val alertHistory: SnapshotStateList<CameraAlert> = mutableStateListOf()

    // Whether the control channel is delivering, which is a different fact from whether
    // pictures are. Between them they answer "is this monitor working".
    private var controlUp by mutableStateOf(false)
    private var lastLoudAt by mutableStateOf(0L)
    private val heardMeter = SoundDetector()

    // This is also the channel a parent changes the nursery device's settings over.
    private val outgoing = MutableSharedFlow<ControlMessage>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val audioPlayer = createAudioPlayer(AudioConfig())

    // One client for the life of the session, not one per toggle. "Until quiet" turns the
    // sound on and off by itself, and each cycle used to build and tear down a whole Ktor
    // client — engine, thread pool and sockets — for a socket that lives for a minute.
    private val audioClient = ViewerClient(endpoint)

    /** The picture's stream, for whichever view is showing it. */
    val feed = VideoFeed(endpoint)

    /** How the parent is looking at the picture. Kept here so that folding does not undo it. */
    val view = PictureView()

    val audioSupported: Boolean get() = audioPlayer != null

    fun start() {
        // The surface on the Lock Screen and in the Dynamic Island, and the foreground service
        // that keeps this device *allowed* to watch once the parent switches app. The first is
        // only something to look at; without the second the sockets are frozen the moment the
        // app leaves the screen.
        liveSessions.startViewing(endpoint)
        PlatformViewingSession.begin(endpoint.name)
        showOnLockScreen()
        if (!videoRendersBehindUi) {
            // The data-saver setting, asked of the camera rather than applied here.
            scope.launch {
                feed.run(settings.dataSaverFps, onStatus = { status = it }, onError = { failure = it })
            }
        }
        runControl()
        watchHealth()
        dismissAlertsInTime()
        playSound()
        stopSoundWhenQuiet()
    }

    fun close() {
        scope.cancel()
        audioPlayer?.stop()
        audioClient.close()
        liveSessions.stopViewing()
        PlatformViewingSession.end()
    }

    /** The parent asked to hear the room: by tapping an alert, for one. */
    fun listen() {
        audioOn = true
        listeningBecauseOfAlert = false
    }

    /** The parent takes the decision back. Whatever an alert did, this is now their setting. */
    fun toggleSound() {
        audioOn = !audioOn
        listeningBecauseOfAlert = false
    }

    /** Clears the banner and nothing else; the event stays in [alertHistory]. */
    fun dismissAlert() {
        alert = null
    }

    fun send(change: ControlMessage) {
        outgoing.tryEmit(change)
    }

    // The status chip's own words, so a glance at the phone face-down on the bed and a glance
    // at the app say the same thing. This is also how an alert reaches the Lock Screen: the
    // running session is updated in place rather than a second notification being posted on
    // top of it — see [raiseAlert].
    //
    // A snapshotFlow, not an effect keyed on the two. Compose stops recomposing while the app
    // is off the screen, and a keyed effect only restarts when it is recomposed — so the Lock
    // Screen, which is read precisely when the app is not showing, stopped being updated the
    // moment it was needed. The same goes for the sound and banner effects below.
    private fun showOnLockScreen() {
        scope.launch {
            snapshotFlow { status.describe().first to alert?.oneLine }.collect { (label, line) ->
                liveSessions.updateViewing(statusLabel = label, alert = line)
            }
        }
    }

    // Control channel: status, alerts, and a round-trip ping that doubles as the
    // connection's health check.
    private fun runControl() {
        scope.launch {
            val client = ViewerClient(endpoint)
            val pinger = launch {
                while (true) {
                    delay(PING_INTERVAL_MILLIS)
                    outgoing.emit(ControlMessage.Ping(nowMillis()))
                }
            }
            // Status arrives every two seconds, and writing the list to disk on each was some
            // fifteen thousand writes a night to say the same thing.
            var rememberedAs: String? = null
            var sessions = 0
            try {
                while (true) {
                    runCatching {
                        // A camera that loses power never closes its socket. It answers a ping
                        // every five seconds, so three missed is a dead link rather than a slow
                        // one, and the way back is to reconnect.
                        client.control(outgoing).timeout(CONTROL_SILENCE).collect { message ->
                            if (!controlUp) {
                                controlUp = true
                                if (sessions++ > 0) streamEpoch++
                            }
                            when (message) {
                                is ControlMessage.Status -> {
                                    cameraStatus = message
                                    // Remembered only once a camera has actually answered, and
                                    // under the name it calls itself. An address that refused is
                                    // not worth offering tomorrow, and "Nursery" is a great deal
                                    // easier to recognise than 192.168.1.42.
                                    val name = message.deviceName.ifBlank { endpoint.name }
                                    if (name != rememberedAs) {
                                        rememberedAs = name
                                        settings.rememberCamera(
                                            name = name,
                                            host = endpoint.host,
                                            port = endpoint.port,
                                            atMillis = nowMillis(),
                                        )
                                    }
                                }
                                is ControlMessage.Pong ->
                                    latencyMillis = nowMillis() - message.nonce
                                is ControlMessage.MotionEvent -> {
                                    val raised = CameraAlert(
                                        kind = AlertKind.MOTION,
                                        // This device's clock, not the camera's. The parent
                                        // compares it with the time on this screen, and an old
                                        // phone kept offline drifts by minutes.
                                        atMillis = nowMillis(),
                                        magnitude = message.intensity,
                                    )
                                    alert = raised
                                    alertHistory.record(raised)
                                    raiseAlert(
                                        endpoint.named(cameraStatus),
                                        raised,
                                        settings.motionAlerts,
                                    )
                                    if (settings.listenOnAlert != ListenOnAlert.OFF && !audioOn) {
                                        audioOn = true
                                        listeningBecauseOfAlert = true
                                    }
                                    lastLoudAt = nowMillis()
                                }
                                is ControlMessage.SoundEvent -> {
                                    val raised = CameraAlert(
                                        kind = AlertKind.SOUND,
                                        atMillis = nowMillis(),
                                        magnitude = message.level,
                                    )
                                    alert = raised
                                    alertHistory.record(raised)
                                    raiseAlert(
                                        endpoint.named(cameraStatus),
                                        raised,
                                        settings.soundAlerts,
                                    )
                                    // The whole point of the setting: the app has just said it
                                    // heard something, and hearing it is the next thing the
                                    // parent wants — before they have crossed the room to the
                                    // remote, by which time it has usually stopped.
                                    if (settings.listenOnAlert != ListenOnAlert.OFF && !audioOn) {
                                        audioOn = true
                                        listeningBecauseOfAlert = true
                                    }
                                    lastLoudAt = nowMillis()
                                }
                                else -> Unit
                            }
                        }
                    }
                    controlUp = false
                    latencyMillis = null
                    // Readings of a room nobody is measuring any more. "Movement 0%" from a camera
                    // that is gone reads as a quiet baby.
                    cameraStatus = cameraStatus?.copy(
                        batteryPercent = -1,
                        temperatureC = -1f,
                        soundLevel = -1f,
                        motionLevel = -1f,
                    )
                    delay(RECONNECT_DELAY_MILLIS)
                }
            } finally {
                pinger.cancel()
                client.close()
            }
        }
    }

    // The alert the camera cannot send: that it has gone.
    //
    // Everything else here fails quietly — a chip changes, the picture dims — and a parent who
    // is asleep sees none of it. Only after the camera has worked once, because a camera that
    // never answered is being looked at; and only after half a minute, because WiFi blinks.
    //
    // Counted in ticks rather than read off the clock: a phone that was suspended for an hour
    // would otherwise wake up, see an hour of silence and announce a fault that is its own.
    private fun watchHealth() {
        scope.launch {
            var worked = false
            var badTicks = 0
            while (true) {
                delay(HEALTH_TICK_MILLIS)
                if (controlUp && status == VideoStatus.LIVE) {
                    worked = true
                    badTicks = 0
                    continue
                }
                if (!worked || ++badTicks != HEALTH_BAD_TICKS) continue
                val lost = CameraAlert(AlertKind.CONNECTION, nowMillis(), magnitude = 0f)
                alert = lost
                alertHistory.record(lost)
                // A parent who has turned both kinds off has asked not to be interrupted at all.
                raiseAlert(
                    endpoint.named(cameraStatus),
                    lost,
                    settings.motionAlerts || settings.soundAlerts,
                )
            }
        }
    }

    // Keyed on the alert itself, so a second event replaces the first *and* restarts the
    // dwell. It clears itself after five seconds whether or not anybody presses "Got it" —
    // the banner covers the top of the picture, and on a television nobody is going to walk
    // over and dismiss it, so a banner that waits to be acknowledged is a banner sitting
    // over the cot all night. Five seconds is long enough to read two short lines.
    // The event stays in the history either way, and in the notification shade.
    private fun dismissAlertsInTime() {
        scope.launch {
            snapshotFlow { alert }.collectLatest { shown ->
                if (shown == null) return@collectLatest
                delay(ALERT_VISIBLE_MILLIS)
                alert = null
            }
        }
    }

    // Audio reconnects on its own like the video does: a socket dropped by a roaming phone
    // used to leave sound dead until the parent noticed and toggled it twice.
    private fun playSound() {
        scope.launch {
            val player = audioPlayer
            snapshotFlow { audioOn }.collectLatest { on ->
                if (!on || player == null) {
                    heardLevel = 0f
                    return@collectLatest
                }
                // Off the main thread, and this is not a nicety — it is why the app froze.
                //
                // A LaunchedEffect body runs on the composition's dispatcher, which on Android is
                // the UI thread, and `collect` runs its lambda in the *collector's* context. So
                // every audio chunk was calling AudioTrack.write() on the main thread, and in
                // MODE_STREAM that call blocks until the track has room — about a tenth of a second,
                // ten times a second, for as long as the sound was on. The RMS pass over each chunk
                // was on the main thread too. The UI thread was starved from the moment sound
                // started: the picture juddered, the remote stopped responding, and Android
                // eventually killed the app for not answering.
                //
                // It was always broken; it only became easy to hit when an alert started turning the
                // sound on by itself.
                withContext(Dispatchers.Default) {
                    player.start()
                    try {
                        while (true) {
                            runCatching {
                                audioClient.audioChunks().timeout(CONTROL_SILENCE).collect { chunk ->
                                    player.write(chunk)
                                    // Measured off the chunks already on their way to the speaker,
                                    // with the same detector the camera runs. It reports what *this*
                                    // device is hearing, which is the honest reading for a rail on
                                    // the far end of a network — and it costs one pass over a buffer
                                    // that has already been decoded and copied.
                                    heardMeter.submit(chunk, nowMillis())
                                    // Snapshot state is safe to write from any thread; Compose
                                    // schedules the recomposition itself.
                                    heardLevel = heardMeter.lastLevel
                                    // The clock "until quiet" runs against. Anything above the floor
                                    // counts as the room still being awake — this is deliberately a
                                    // lower bar than the camera's alert threshold, so a baby who has
                                    // settled to grizzling does not get the speaker cut mid-grizzle.
                                    if (heardMeter.lastLevel >= QUIET_LEVEL) lastLoudAt = nowMillis()
                                }
                            }
                            delay(RECONNECT_DELAY_MILLIS)
                        }
                    } finally {
                        player.stop()
                        heardLevel = 0f
                    }
                }
            }
        }
    }

    // "Until quiet": the sound an alert switched on turns itself off again once the nursery
    // has been still for a while. Only ever the sound *this* turned on — [listeningBecauseOfAlert]
    // is cleared the moment the parent touches the control, so a deliberate listen is never
    // cut short.
    private fun stopSoundWhenQuiet() {
        scope.launch {
            snapshotFlow { listeningBecauseOfAlert && audioOn }.collectLatest { borrowed ->
                if (!borrowed) return@collectLatest
                if (settings.listenOnAlert != ListenOnAlert.UNTIL_QUIET) return@collectLatest
                while (true) {
                    delay(QUIET_CHECK_MILLIS)
                    if (nowMillis() - lastLoudAt < QUIET_FOR_MILLIS) continue
                    audioOn = false
                    listeningBecauseOfAlert = false
                    return@collectLatest
                }
            }
        }
    }
}

/** Turned, zoomed and moved: this device's view of the picture, and nobody else's. */
class PictureView {
    var spin by mutableIntStateOf(0)
    var zoom by mutableStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var viewport by mutableStateOf(IntSize.Zero)

    /** Width over height, or zero until a frame has arrived. */
    var frameAspect by mutableStateOf(0f)
    var rotationHintSeen by mutableStateOf(false)
}

private fun CameraEndpoint.named(status: ControlMessage.Status?): CameraEndpoint {
    val reported = status?.deviceName?.takeIf { it.isNotBlank() } ?: return this
    return if (reported == name) this else copy(name = reported)
}

/**
 * Puts a motion or sound alert in front of the parent, on every surface at once.
 *
 * Both, deliberately, and not one or the other. Updating the live session changes what the
 * Lock Screen and the Dynamic Island show, but it makes no sound and no haptic — ActivityKit
 * updates are silent, and the library's bridge exposes no alert configuration — so a session
 * on its own reaches a parent who is looking and nobody else. The notification is what reaches
 * a parent who is asleep. The session then carries the same alert onward, staying current
 * after the banner has been dismissed.
 */
private fun raiseAlert(endpoint: CameraEndpoint, alert: CameraAlert, notify: Boolean) {
    // The in-app banner and the history are unconditional — they are the screen doing its
    // job. Only the system notification is a preference, because it is the only part that
    // interrupts a parent who did not ask to be interrupted.
    if (!notify) return
    notifyAlert(endpoint, alert)
}

/** Newest first, capped — this is a glance-at list, not a log. */
private fun MutableList<CameraAlert>.record(alert: CameraAlert) {
    add(0, alert)
    while (size > ALERT_HISTORY_MAX) removeAt(lastIndex)
}

private const val ALERT_HISTORY_MAX = 20

private const val PING_INTERVAL_MILLIS = 5000L

/** Three pings unanswered. */
private val CONTROL_SILENCE = 15.seconds

/** Six ticks of five seconds: half a minute with nothing arriving. */
private const val HEALTH_TICK_MILLIS = 5_000L

private const val HEALTH_BAD_TICKS = 6

/**
 * How quiet counts as quiet, and for how long.
 *
 * Thirty seconds rather than a few: a baby who has gone back to sleep does it in fits, and a
 * speaker that cuts out after five seconds of silence and comes back on the next snuffle is
 * worse than one that simply stays on.
 */
private const val QUIET_LEVEL = 0.02f

private const val QUIET_FOR_MILLIS = 30_000L

private const val QUIET_CHECK_MILLIS = 2_000L

private const val RECONNECT_DELAY_MILLIS = 1500L

private const val ALERT_VISIBLE_MILLIS = 5_000L
