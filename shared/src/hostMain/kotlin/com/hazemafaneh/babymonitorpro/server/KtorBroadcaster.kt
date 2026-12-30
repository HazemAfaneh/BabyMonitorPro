package com.hazemafaneh.babymonitorpro.server

import com.hazemafaneh.babymonitorpro.capture.CameraController
import com.hazemafaneh.babymonitorpro.capture.MicController
import com.hazemafaneh.babymonitorpro.capture.SyntheticVideoSource
import com.hazemafaneh.babymonitorpro.capture.isCameraAvailable
import com.hazemafaneh.babymonitorpro.capture.isMicrophoneAvailable
import com.hazemafaneh.babymonitorpro.capture.downscaleToGray
import com.hazemafaneh.babymonitorpro.capture.hasMultipleCameras
import com.hazemafaneh.babymonitorpro.capture.allIpv4Addresses
import com.hazemafaneh.babymonitorpro.capture.localIpv4Addresses
import com.hazemafaneh.babymonitorpro.discovery.Tailnet
import com.hazemafaneh.babymonitorpro.client.ViewerClient
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.core.nowMillis
import com.hazemafaneh.babymonitorpro.core.readBattery
import com.hazemafaneh.babymonitorpro.detect.MotionDetector
import com.hazemafaneh.babymonitorpro.detect.SoundDetector
import com.hazemafaneh.babymonitorpro.discovery.createAdvertiser
import com.hazemafaneh.babymonitorpro.notify.liveSessions
import com.hazemafaneh.babymonitorpro.protocol.ControlMessage
import com.hazemafaneh.babymonitorpro.protocol.DeviceInfoResponse
import com.hazemafaneh.babymonitorpro.store.sanitised
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile

class KtorBroadcaster : Broadcaster {

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, failure ->
            // The last line of defence. An uncaught exception here ends the process on
            // Android, and a nursery phone that has quietly closed the app is a monitor that
            // is off with nobody told.
            println("BabyMonitor: broadcaster fault: $failure")
        },
    )

    /**
     * One start or stop at a time. They arrive from the camera screen, a viewer, the port
     * check and the retry button, and two interleaved left two cameras open on one socket.
     */
    private val lifecycle = Mutex()

    /** Everything that belongs to the running broadcast, and dies with it. */
    @Volatile
    private var session: CoroutineScope? = null

    // replay = 1 so a viewer that connects mid-stream sees a picture immediately;
    // DROP_OLDEST so one slow viewer can never stall capture.
    private val frameFlow = MutableSharedFlow<ByteArray>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val audioFlow = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val eventFlow = MutableSharedFlow<ControlMessage>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val _state = MutableStateFlow(BroadcastState())
    override val state = _state.asStateFlow()
    override val frames: Flow<ByteArray> = frameFlow.asSharedFlow()
    override val events: Flow<ControlMessage> = eventFlow.asSharedFlow()

    private var config: BroadcastConfig? = null
        set(value) {
            field = value
            _activeConfig.value = value
        }

    private val _activeConfig = MutableStateFlow<BroadcastConfig?>(null)
    override val activeConfig: BroadcastConfig? get() = _activeConfig.value
    private var camera: CameraController? = null
    private var mic: MicController? = null
    private val advertiser = createAdvertiser()
    private val motionDetector = MotionDetector()
    private val soundDetector = SoundDetector()
    private val _soundLevel = MutableStateFlow(0f)
    override val soundLevel: StateFlow<Float> = _soundLevel
    private val _motionLevel = MutableStateFlow(0f)
    override val motionLevel: StateFlow<Float> = _motionLevel
    private var videoJob: Job? = null
    private var audioJob: Job? = null
    private var startedAt: Long = 0

    /** When a frame last arrived from the camera. The watchdog's only input. */
    @Volatile
    private var lastFrameAt: Long = 0

    /** The same for the microphone. */
    @Volatile
    private var lastAudioAt: Long = 0

    /** Until when movement is assumed to be the camera's own doing. See [ignoreMotionBriefly]. */
    @Volatile
    private var ignoreMotionUntil: Long = 0

    override var onRemoteSettings: ((ControlMessage.SetCameraSettings) -> Unit)? = null

    private val server = BroadcastServer(
        frames = frameFlow.asSharedFlow(),
        audio = audioFlow.asSharedFlow(),
        outbound = eventFlow.asSharedFlow(),
        statusProvider = ::currentStatus,
        infoProvider = ::currentInfo,
        onViewerCountChanged = { count ->
            _state.update { it.copy(viewerCount = count) }
            publishBroadcastSession()
        },
        onControlMessage = ::handleControlMessage,
    )

    /**
     * Runs in the broadcaster's scope and is merely *awaited* by the caller.
     *
     * The caller is a screen, and a screen can be left halfway through: cancelled between
     * opening the camera and binding the port, a start used to leave the camera filming with
     * nothing in [state] to say so and nothing on screen to stop it.
     */
    override suspend fun start(config: BroadcastConfig) {
        scope.launch {
            lifecycle.withLock {
                // A remote change is persisted, applied here, and then noticed a second time by
                // the camera screen comparing its settings. The second ask is already true.
                if (_state.value.running && this@KtorBroadcaster.config == config) return@withLock
                startLocked(config)
            }
        }.join()
    }

    private suspend fun startLocked(requested: BroadcastConfig) {
        // A restart keeps the platform session. Dropping and re-raising the foreground service
        // is not possible while the nursery phone is locked: Android refuses to start a camera
        // service from the background, so a picture-size change made from the kitchen would
        // have ended the broadcast rather than restarted it.
        val restarting = _state.value.running
        teardown(keepPlatformSession = restarting)

        this.config = requested
        startedAt = nowMillis()

        motionDetector.sensitivity = requested.motionSensitivity
        soundDetector.sensitivity = requested.soundSensitivity
        motionDetector.reset()
        soundDetector.reset()

        val synthetic = requested.useSyntheticVideo || !isCameraAvailable()
        val micAvailable = isMicrophoneAvailable()

        // Published before the socket opens: a viewer that reconnects the instant it does is
        // counted into this state, and publishing afterwards reset that count to zero.
        _state.value = BroadcastState(
            running = true,
            viewerCount = 0,
            // LAN addresses first, then any tailnet address this device holds. A parent
            // pairing a device that will watch from outside the house needs the 100.x
            // address, and it is not an address they can look up anywhere else on the phone.
            addresses = localIpv4Addresses() + allIpv4Addresses().filter(Tailnet::isTailnetAddress),
            port = requested.port,
            videoActive = true,
            audioActive = micAvailable,
            syntheticVideo = synthetic,
            usingFrontCamera = requested.capture.useFrontCamera,
            canSwitchCamera = !synthetic && hasMultipleCameras(),
            motionSensitivity = requested.motionSensitivity,
            soundSensitivity = requested.soundSensitivity,
        )

        val opened = runCatching { server.start(requested.port) }
        if (opened.isFailure) {
            failOnPort(requested.port)
            return
        }

        val running = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
        session = running

        lastFrameAt = nowMillis()
        lastAudioAt = nowMillis()
        startVideo(running, synthetic)
        if (micAvailable) startAudio(running, requested)

        advertiser?.start(requested.deviceName, requested.port)
        if (!restarting) PlatformBroadcastSession.begin(requested.deviceName)
        // Driven from here rather than from the camera screen: the screen is disposed the
        // moment the parent opens Settings or backgrounds the app, and those are precisely
        // the moments this surface exists for. The server's lifetime is the honest one.
        liveSessions.startBroadcasting(requested.deviceName)
        publishBroadcastSession()

        running.launch { verifyListening(running, requested) }
        watchCapture(running, requested, synthetic, micAvailable)

        // A status every couple of seconds while broadcasting.
        //
        // Status used to be sent only when something changed, which is right for everything
        // in it except the two live readings — and those are what a viewer's threshold
        // sliders draw their marks from. Two seconds is slow enough to be invisible on the
        // wire (one small JSON object per viewer) and quick enough that a mark moves while a
        // parent is watching the room it describes.
        running.launch {
            while (true) {
                delay(LEVEL_BROADCAST_MILLIS)
                eventFlow.tryEmit(currentStatus())
            }
        }
    }

    /**
     * Opens the camera and pumps its frames, and can be called again to reopen it.
     *
     * Separate from [start] because the camera is not ours to keep. Locking the nursery phone
     * hands the whole camera stack to the system, and it comes back disconnected: the capture
     * session is closed underneath CameraX, the frame flow simply stops, and nothing throws —
     * the server goes on answering `/stream` with the last frame it had. That is the worst
     * possible failure for a baby monitor, because a frozen picture of a sleeping baby looks
     * exactly like a sleeping baby.
     *
     * So the pipeline is restartable, and [watchCapture] restarts it.
     */
    private fun startVideo(session: CoroutineScope, synthetic: Boolean) {
        // The live config, not the one the broadcast began with: a camera reopened by the
        // watchdog must come back on the lens the parent has since switched to.
        val capture = config?.capture ?: return
        videoJob = session.launch {
            guarded("camera") {
                val source = if (synthetic) {
                    SyntheticVideoSource(capture).frames
                } else {
                    val controller = CameraController(capture)
                    camera = controller
                    controller.start()
                    if (_state.value.torchOn) controller.setTorch(true)
                    controller.frames
                }
                var settled = false
                source.collect { jpeg ->
                    if (!settled) {
                        settled = true
                        ignoreMotionBriefly()
                    }
                    lastFrameAt = nowMillis()
                    if (!_state.value.videoActive) _state.update { it.copy(videoActive = true) }
                    frameFlow.emit(jpeg)
                    inspectForMotion(jpeg)
                }
            }
        }
    }

    private fun startAudio(session: CoroutineScope, config: BroadcastConfig) {
        audioJob = session.launch {
            guarded("microphone") {
                val controller = MicController(config.audio)
                mic = controller
                controller.start()
                controller.samples.collect { chunk ->
                    lastAudioAt = nowMillis()
                    if (!_state.value.audioActive) {
                        _state.update { it.copy(audioActive = true) }
                        eventFlow.tryEmit(currentStatus())
                    }
                    audioFlow.emit(chunk)
                    inspectForSound(chunk)
                }
            }
        }
    }

    /** A capture failure is logged and left for the watchdog; it must never end the process. */
    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            println("BabyMonitor: $what stopped: $failure")
        }
    }

    /**
     * Notices a camera or a microphone that has stopped producing and opens it again.
     *
     * Capture stopping is not an error anyone reports — the flow just goes quiet — so the only
     * way to know is to watch the clock. [CAPTURE_STALL_MILLIS] is several times the slowest
     * frame interval the app offers, so a merely slow camera is never restarted; only a dead
     * one is. The microphone needs the same care: a phone call takes it away, and a monitor
     * that is silent because it is deaf sounds exactly like a sleeping baby.
     *
     * Restarting means tearing the controller down and building a new one, because a
     * disconnected CameraX session cannot be revived — rebinding to the same instance gets the
     * same closed device back.
     *
     * Lives in the session's scope, so it ends with the broadcast it belongs to. It used to
     * outlive it: every restart left another watchdog behind, each holding the settings of the
     * broadcast that made it and each ready to open the camera with them.
     */
    private fun watchCapture(
        session: CoroutineScope,
        config: BroadcastConfig,
        synthetic: Boolean,
        micAvailable: Boolean,
    ) {
        session.launch {
            while (true) {
                delay(CAPTURE_CHECK_MILLIS)

                if (nowMillis() - lastFrameAt >= CAPTURE_STALL_MILLIS) {
                    videoJob?.cancelAndJoin()
                    guarded("camera") { camera?.stop() }
                    // The replayed frame goes too. Every viewer that reconnected was handed it,
                    // drew it and said "Live" over a picture minutes old.
                    dropLastFrame()
                    camera = null
                    // Marked before the restart, so a camera that takes a moment to open is
                    // not immediately declared stalled again.
                    lastFrameAt = nowMillis()
                    startVideo(session, synthetic)
                }

                if (micAvailable && nowMillis() - lastAudioAt >= CAPTURE_STALL_MILLIS) {
                    // Said out loud: viewers read this and stop promising sound.
                    _soundLevel.value = 0f
                    if (_state.value.audioActive) {
                        _state.update { it.copy(audioActive = false) }
                        eventFlow.tryEmit(currentStatus())
                    }
                    audioJob?.cancelAndJoin()
                    guarded("microphone") { mic?.stop() }
                    mic = null
                    lastAudioAt = nowMillis()
                    startAudio(session, config)
                }
            }
        }
    }

    /**
     * A refused port normally throws out of `server.start`, but the engine finishes coming up on
     * its own coroutine, so `start()` returning is not proof that anything answers. Without this
     * the camera screen prints a pairing address and a QR code for a port that refuses every
     * connection, and the viewer takes the blame.
     */
    private suspend fun verifyListening(session: CoroutineScope, config: BroadcastConfig) {
        val endpoint = CameraEndpoint(name = config.deviceName, host = LOOPBACK, port = config.port)
        val probe = ViewerClient(endpoint)
        try {
            val deadline = nowMillis() + SELF_CHECK_TIMEOUT_MILLIS
            while (nowMillis() < deadline) {
                if (runCatching { probe.fetchInfo() }.isSuccess) return
                delay(SELF_CHECK_RETRY_MILLIS)
            }
            // From the outer scope, because this coroutine belongs to the session it is about
            // to end — and only if that session is still the current one. A probe left over
            // from an earlier start must not take a later, healthy broadcast down.
            scope.launch {
                lifecycle.withLock {
                    if (this@KtorBroadcaster.session === session) failOnPort(config.port)
                }
            }
        } finally {
            probe.close()
        }
    }

    /**
     * Torn all the way down rather than left half-up: a capture pipeline feeding a socket
     * nothing can reach burns the camera and the battery, and the pairing card would still be
     * printing an address that only ever refuses.
     */
    private suspend fun failOnPort(port: Int) {
        teardown()
        _state.value = BroadcastState(
            port = port,
            portUnavailable = true,
            lastError = "Port $port is already in use on this device.",
        )
        liveSessions.stopBroadcasting()
    }

    override suspend fun stop() {
        scope.launch {
            lifecycle.withLock {
                teardown()
                _state.value = BroadcastState(running = false)
                liveSessions.stopBroadcasting()
            }
        }.join()
    }

    /**
     * Everything [stop] does except resetting the state, so the port-conflict path can tear
     * the pipeline down and then publish a fault instead of a blank slate.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun dropLastFrame() {
        frameFlow.resetReplayCache()
        _motionLevel.value = 0f
        _state.update { it.copy(videoActive = false) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun teardown(keepPlatformSession: Boolean = false) {
        // A meter left holding the last level a stopped microphone heard is a meter that
        // says the room is noisy when nothing is listening to it.
        _soundLevel.value = 0f
        _motionLevel.value = 0f
        // The whole session at once — capture, watchdog, status ticker and port check — so
        // nothing from this broadcast can reopen the camera after it has been closed.
        session?.coroutineContext?.get(Job)?.cancelAndJoin()
        session = null
        videoJob = null
        audioJob = null
        guarded("camera") { camera?.stop() }
        guarded("microphone") { mic?.stop() }
        camera = null
        mic = null
        advertiser?.stop()
        server.stop()
        // The replayed frame is the last thing the *previous* broadcast saw. Handed to the
        // first viewer of the next one, it is an old picture presented as a live one.
        frameFlow.resetReplayCache()
        if (!keepPlatformSession) PlatformBroadcastSession.end()
    }

    override fun requestStop() {
        // The broadcaster's own scope, not the caller's: this has to survive the caller.
        scope.launch { stop() }
    }

    override fun retryOnPort(port: Int) {
        val previous = config ?: return
        // The broadcaster's scope for the same reason as requestStop: the tap that starts
        // this recomposes the screen that made it.
        scope.launch { start(previous.copy(port = port)) }
    }

    override fun setSensitivity(motion: Int, sound: Int) {
        motionDetector.sensitivity = motion
        soundDetector.sensitivity = sound
        // Kept in the config too, or the next restart quietly puts the old thresholds back.
        config = config?.copy(
            motionSensitivity = motion.coerceIn(0, 100),
            soundSensitivity = sound.coerceIn(0, 100),
        )
        _state.update {
            it.copy(
                motionSensitivity = motion.coerceIn(0, 100),
                soundSensitivity = sound.coerceIn(0, 100),
            )
        }
        // Tell every connected viewer, not just the one that moved the slider.
        eventFlow.tryEmit(currentStatus())
    }

    override fun switchCamera() {
        val controller = camera ?: return
        ignoreMotionBriefly()
        controller.switchCamera()
        // The controller owns the lens; mirroring the flag here keeps the UI honest
        // without widening the expect class.
        _state.update { it.copy(usingFrontCamera = !it.usingFrontCamera, torchOn = false) }
        config = config?.let {
            it.copy(capture = it.capture.copy(useFrontCamera = _state.value.usingFrontCamera))
        }
        eventFlow.tryEmit(currentStatus())
    }

    override fun setTorch(enabled: Boolean) {
        ignoreMotionBriefly()
        camera?.setTorch(enabled)
        // Mirrored into the state so a viewer's torch switch shows what the room is actually
        // doing rather than what it last asked for.
        _state.update { it.copy(torchOn = enabled) }
        eventFlow.tryEmit(currentStatus())
    }

    /**
     * Mirrors the current state onto the system's live surface.
     *
     * Same vocabulary the camera screen's status chip uses, because the two are read within
     * seconds of each other and disagreeing about what the camera is doing would be worse
     * than saying nothing.
     */
    private fun publishBroadcastSession() {
        val snapshot = _state.value
        if (!snapshot.running) return
        liveSessions.updateBroadcasting(
            statusLabel = when {
                snapshot.syntheticVideo -> "Test pattern"
                !snapshot.videoActive -> "Sound only"
                else -> "Broadcasting"
            },
            viewerCount = snapshot.viewerCount,
            address = snapshot.primaryAddress?.let { "$it:${snapshot.port}" },
        )
    }

    /**
     * Opening the camera, flipping the lens and lighting the torch all change every pixel at
     * once, and none of them is the baby. Without this each one told every viewer there was a
     * lot of movement in the nursery.
     */
    private fun ignoreMotionBriefly() {
        ignoreMotionUntil = nowMillis() + MOTION_SETTLE_MILLIS
    }

    private fun inspectForMotion(jpeg: ByteArray) {
        val gray = downscaleToGray(jpeg, DETECT_WIDTH, DETECT_HEIGHT) ?: return
        if (nowMillis() < ignoreMotionUntil) {
            // Keep the reference frame current without judging it: the change being skipped
            // is one the app made itself.
            motionDetector.reset()
            motionDetector.submit(gray, nowMillis())
            _motionLevel.value = 0f
            return
        }
        val fired = motionDetector.submit(gray, nowMillis())
        // Published on every frame, not only on a firing one — the readings that did *not*
        // raise an alert are exactly the ones a parent is setting the threshold against.
        _motionLevel.value = motionDetector.lastRatio
        if (fired) {
            eventFlow.tryEmit(
                ControlMessage.MotionEvent(
                    atMillis = nowMillis(),
                    intensity = motionDetector.lastRatio,
                ),
            )
        }
    }

    private fun inspectForSound(pcm: ByteArray) {
        val fired = soundDetector.submit(pcm, nowMillis())
        // Published on every chunk, not only on a firing one: the meter's job is to show the
        // parent what the room sounds like while they set the threshold against it, which is
        // precisely the levels that did *not* raise an alert.
        _soundLevel.value = soundDetector.lastLevel
        if (fired) {
            eventFlow.tryEmit(
                ControlMessage.SoundEvent(
                    atMillis = nowMillis(),
                    level = soundDetector.lastLevel,
                ),
            )
        }
    }

    private fun handleControlMessage(message: ControlMessage) {
        when (message) {
            is ControlMessage.SetSensitivity -> setSensitivity(message.motion, message.sound)
            is ControlMessage.SetCameraSettings -> applyRemoteSettings(message)
            else -> Unit
        }
    }

    /**
     * A viewer changing this camera's settings from the other end of the house.
     *
     * Null means "leave it alone", so a parent turning the torch on does not have to restate
     * the sensitivity they set last week. Everything that can be applied without touching the
     * capture pipeline is applied immediately; geometry and frame rate need the camera
     * rebound, which is a second of black picture, so they are done last and only when they
     * actually changed.
     *
     * Every path ends in a fresh Status to *all* viewers, because two parents watching the
     * same cot must not disagree about which way the lens is pointing.
     */
    private fun applyRemoteSettings(received: ControlMessage.SetCameraSettings) {
        if (config == null) return
        // Any device on the WiFi can send this, so nothing in it is trusted as a number: a
        // frame rate of zero is a division by zero in the capture loop.
        val message = received.sanitised()

        // Persisted before it is applied, so a change survives the restart that some of these
        // require — and so this device's own settings screen agrees with what the parent just
        // did from the other room.
        onRemoteSettings?.invoke(message)

        if (message.motionSensitivity != null || message.soundSensitivity != null) {
            setSensitivity(
                message.motionSensitivity ?: _state.value.motionSensitivity,
                message.soundSensitivity ?: _state.value.soundSensitivity,
            )
        }
        message.useFrontCamera?.let { wanted ->
            if (wanted != _state.value.usingFrontCamera) switchCamera()
        }
        message.torchOn?.let(::setTorch)

        // Read after the changes above, which update it: restarting from an earlier copy would
        // undo the very thresholds this message just set.
        val current = config ?: return
        val renamed = message.deviceName?.takeIf { it != current.deviceName }
        val capture = current.capture
        val geometry = capture.copy(
            width = message.videoWidth ?: capture.width,
            height = message.videoHeight ?: capture.height,
            fps = message.frameRate ?: capture.fps,
        )

        if (geometry != capture || renamed != null) {
            // A restart, because capture geometry is fixed when the camera binds and the
            // advertised name is fixed when mDNS registers. The viewer that asked for this
            // knows a blink is coming; the others get their Status either way.
            scope.launch {
                start(current.copy(deviceName = renamed ?: current.deviceName, capture = geometry))
            }
            return
        }

        eventFlow.tryEmit(currentStatus())
    }

    private fun currentStatus(): ControlMessage.Status {
        val snapshot = _state.value
        val battery = readBattery()
        val capture = config?.capture
        return ControlMessage.Status(
            deviceName = config?.deviceName ?: "Camera",
            viewerCount = snapshot.viewerCount,
            streaming = snapshot.running,
            audioAvailable = snapshot.audioActive,
            motionSensitivity = snapshot.motionSensitivity,
            soundSensitivity = snapshot.soundSensitivity,
            uptimeMillis = if (startedAt == 0L) 0 else nowMillis() - startedAt,
            // Read fresh on every status rather than cached: a status is sent on connect and
            // whenever something changes, which is exactly when a viewer wants a current
            // number — and reading a battery percentage costs a system property lookup.
            batteryPercent = battery.percent,
            charging = battery.charging,
            temperatureC = battery.temperatureC,
            usingFrontCamera = snapshot.usingFrontCamera,
            canSwitchCamera = snapshot.canSwitchCamera,
            torchOn = snapshot.torchOn,
            videoWidth = capture?.width ?: 1280,
            videoHeight = capture?.height ?: 720,
            frameRate = capture?.fps ?: 12,
            soundLevel = if (snapshot.audioActive) _soundLevel.value else -1f,
            motionLevel = if (snapshot.videoActive) _motionLevel.value else -1f,
        )
    }

    private fun currentInfo(): DeviceInfoResponse {
        val current = config
        val battery = readBattery()
        return DeviceInfoResponse(
            deviceName = current?.deviceName ?: "Camera",
            streaming = _state.value.running,
            videoWidth = current?.capture?.width ?: 1280,
            videoHeight = current?.capture?.height ?: 720,
            audioSampleRate = current?.audio?.sampleRate ?: 16_000,
            batteryPercent = battery.percent,
            charging = battery.charging,
            temperatureC = battery.temperatureC,
        )
    }

    private companion object {
        // The detector's working resolution, per the protocol notes in PROTOCOL.md.
        const val DETECT_WIDTH = 64
        const val DETECT_HEIGHT = 48

        const val LOOPBACK = "127.0.0.1"
        const val SELF_CHECK_TIMEOUT_MILLIS = 5_000L
        const val SELF_CHECK_RETRY_MILLIS = 250L
        const val LEVEL_BROADCAST_MILLIS = 2_000L

        /**
         * Six seconds without a frame is a dead camera. The slowest rate the app offers is
         * 8 fps, so this is roughly fifty missed frames — far outside anything a working
         * camera does, and quick enough that a parent glancing over sees a picture rather
         * than a still.
         */
        const val CAPTURE_STALL_MILLIS = 6_000L
        const val CAPTURE_CHECK_MILLIS = 2_000L

        /** Long enough for a lens to open and its exposure to settle. */
        const val MOTION_SETTLE_MILLIS = 2_000L
    }
}

actual fun createBroadcaster(): Broadcaster? = KtorBroadcaster()
