package com.hazemafaneh.babymonitorpro.ui.screens

import com.hazemafaneh.babymonitorpro.ui.nav.MOVE_MILLIS
import com.hazemafaneh.babymonitorpro.ui.nav.LocalRoomChange
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import com.hazemafaneh.babymonitorpro.ui.nav.movesWithRoom
import com.hazemafaneh.babymonitorpro.ui.nav.rises
import com.hazemafaneh.babymonitorpro.ui.components.RoleHeader
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.saveable.rememberSaveable
import com.hazemafaneh.babymonitorpro.ui.nav.shared
import com.hazemafaneh.babymonitorpro.ui.nav.Shared
import com.hazemafaneh.babymonitorpro.core.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hazemafaneh.babymonitorpro.ui.components.CARD_BORDER
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.border
import com.hazemafaneh.babymonitorpro.core.PairingUri
import com.hazemafaneh.babymonitorpro.server.BroadcastConfig
import com.hazemafaneh.babymonitorpro.server.BroadcastState
import com.hazemafaneh.babymonitorpro.server.Broadcaster
import com.hazemafaneh.babymonitorpro.di.BroadcasterHolder
import com.hazemafaneh.babymonitorpro.store.AppSettings
import com.hazemafaneh.babymonitorpro.ui.KeepScreenAwake
import com.hazemafaneh.babymonitorpro.ui.layout.WindowClass
import com.hazemafaneh.babymonitorpro.ui.layout.gutter
import com.hazemafaneh.babymonitorpro.ui.layout.rememberWindowClass
import com.hazemafaneh.babymonitorpro.ui.layout.windowHeight
import com.hazemafaneh.babymonitorpro.ui.CapturePermissions
import com.hazemafaneh.babymonitorpro.ui.components.PermissionNotice
import com.hazemafaneh.babymonitorpro.ui.rememberCapturePermissions
import com.hazemafaneh.babymonitorpro.ui.components.MoonButton
import com.hazemafaneh.babymonitorpro.ui.components.OverlayPill
import com.hazemafaneh.babymonitorpro.ui.components.PrivacyLine
import com.hazemafaneh.babymonitorpro.ui.components.QrCode
import com.hazemafaneh.babymonitorpro.ui.components.SectionCard
import com.hazemafaneh.babymonitorpro.ui.components.SectionLabel
import com.hazemafaneh.babymonitorpro.ui.components.StatusChip
import com.hazemafaneh.babymonitorpro.ui.components.BroadcastToggleButton
import com.hazemafaneh.babymonitorpro.ui.components.StatusTone
import com.hazemafaneh.babymonitorpro.ui.components.IconPlate
import com.hazemafaneh.babymonitorpro.ui.components.PlateSize
import com.hazemafaneh.babymonitorpro.ui.icons.BmpIcons
import com.hazemafaneh.babymonitorpro.ui.theme.BmpTheme
import com.hazemafaneh.babymonitorpro.ui.theme.Space
import com.hazemafaneh.babymonitorpro.ui.theme.Touch
import com.hazemafaneh.babymonitorpro.ui.video.JpegFrameView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.koinInject

/**
 * Confirm & Pair: is this thing working, and how do I get the other device onto it.
 *
 * The settings that used to share this scroll now live in [CameraSettingsScreen]. They are
 * two unrelated jobs — this one is urgent, done standing in the room, and finished within
 * two minutes; the other is touched roughly once ever. Sharing one scroll pushed the
 * pairing code and the stop action below the fold on a 393pt phone, which is the
 * opposite of the priority.
 */
@Composable
fun CameraScreen(
    night: Boolean,
    onNightChanged: (Boolean) -> Unit,
    onSettings: () -> Unit,
) {
    val settings = koinInject<AppSettings>()
    // Injected, not constructed: opening Settings must not hand that screen a second,
    // socket-less broadcaster.
    val broadcaster = koinInject<BroadcasterHolder>().broadcaster
    val window = rememberWindowClass()

    val stateFlow = remember(broadcaster) {
        broadcaster?.state ?: MutableStateFlow(BroadcastState(running = false))
    }
    val state by stateFlow.collectAsState()

    // Read each time rather than remembered: a viewer can rename this camera while the screen
    // is up, and the stale name would then be compared below and put straight back.
    val deviceName = settings.deviceName

    KeepScreenAwake(enabled = state.running)

    val permissions = rememberCapturePermissions()

    // Both, not just the camera: on Android 14+ a foreground service that claims the
    // microphone type without RECORD_AUDIO granted is killed by the system, and the HTTP
    // server dies with the process.
    // Once, on arrival — not on every change of [needsRequest].
    //
    // Keyed on the flag, this effect re-ran itself into a corner: the parent taps Deny, the
    // flag never changes, and nothing ever asks again. The dialog raised here is the
    // opening offer, and [CapturePermissionNotice] below is the standing one, so a refusal
    // now costs the parent a tap rather than the feature.
    LaunchedEffect(Unit) {
        if (permissions.needsRequest) permissions.request()
    }

    // What this camera would broadcast with, as the settings screen currently has it.
    val wanted = BroadcastConfig(
        deviceName = deviceName,
        // Picture size, frame rate and which lens, all from the settings screen — the
        // capture config used to be the library default, so three settings a parent could
        // change had no effect on what was actually sent.
        port = settings.port,
        capture = settings.captureConfig(),
        motionSensitivity = settings.motionSensitivity,
        soundSensitivity = settings.soundSensitivity,
    )
    val scope = rememberCoroutineScope()

    val start: () -> Unit = {
        scope.launch {
            broadcaster?.start(
                // Started with the lens that is actually live, so restarting after a
                // resolution change does not also undo a lens switch made a minute ago.
                if (broadcaster.state.value.canSwitchCamera) {
                    wanted.copy(
                        capture = wanted.capture.copy(
                            useFrontCamera = broadcaster.state.value.usingFrontCamera,
                        ),
                    )
                } else {
                    wanted
                },
            )
        }
    }

    // Opening this screen no longer puts the nursery on air.
    //
    // It used to: arriving here started the server, and the only way to stop was a button
    // that also threw the parent back to the role picker. So there was no way to look at the
    // screen — to check the framing, to read the pairing code, to change a setting — without
    // broadcasting, and no way to go off air without leaving. Both halves of one decision
    // now sit on one button that leaves the screen where it is.
    //
    // What this effect still does is keep a *running* camera honest about the settings. Most
    // of them can be changed live; capture geometry, the port and the advertised name cannot,
    // because they are fixed when the camera binds and when mDNS registers. A parent who
    // changed the picture size while broadcasting used to come back to a camera still
    // capturing at the old one, with the settings screen cheerfully claiming otherwise.
    LaunchedEffect(broadcaster, permissions.resolved, wanted) {
        if (!permissions.resolved) return@LaunchedEffect
        val current = broadcaster?.activeConfig ?: return@LaunchedEffect
        if (broadcaster.state.value.running != true) return@LaunchedEffect

        if (current.motionSensitivity != wanted.motionSensitivity ||
            current.soundSensitivity != wanted.soundSensitivity
        ) {
            broadcaster.setSensitivity(wanted.motionSensitivity, wanted.soundSensitivity)
        }

        // The lens is not part of the comparison below. It can be flipped on a running camera
        // — from this screen and from a viewer's control panel — so the truth about which one
        // is live is the state, not the config the camera was started with.
        if (wanted.capture.useFrontCamera != broadcaster.state.value.usingFrontCamera &&
            broadcaster.state.value.canSwitchCamera
        ) {
            broadcaster.switchCamera()
        }

        val geometryChanged = current.capture.width != wanted.capture.width ||
            current.capture.height != wanted.capture.height ||
            current.capture.fps != wanted.capture.fps
        if (geometryChanged || current.port != wanted.port || current.deviceName != wanted.deviceName) {
            start()
        }
    }

    // Deliberately no stop-on-dispose. Opening Settings disposes this screen, and tearing
    // the server down for that would drop every viewer the moment a parent went to rename
    // the device. Stopping is now only ever an explicit action — the Stop broadcasting
    // button, which navigates back to the role picker.

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        CameraHeader(
            deviceName = deviceName,
            actionLabel = "Settings",
            onAction = onSettings,
            night = night,
            onNightChanged = onNightChanged,
            modifier = Modifier.padding(horizontal = window.gutter()),
        )

        // Landscape is where the split earns its keep: the two jobs become two columns.
        val wide = window == WindowClass.EXPANDED
        CameraBody(
            wide = wide,
            gutter = window.gutter(),
            picture = {
                PreviewBlock(
                    broadcaster?.frames,
                    state,
                    broadcaster != null,
                    permissions.resolved,
                    permissions.cameraGranted,
                    window,
                    // Takes the height the column has rather than a fraction of the
                    // window: in landscape, the fraction left the bottom half of the
                    // column empty and the picture smaller than the card beside it.
                    modifier = if (wide) Modifier.weight(1f) else Modifier,
                )
                CapturePermissionNotice(permissions)
                AdvisoryBlock(broadcaster != null, permissions.resolved, permissions.cameraGranted, state)
            },
            pairing = {
                PortConflictBanner(state, broadcaster)
                PairCard(state, window)
                Spacer(Modifier.height(Space.sm))
                // The same slot on every screen: this address, on your network, right now.
                // A parent can check it against their own router, which is not true of a
                // paragraph — and it sits with the pairing card because that is the moment
                // they are deciding whether to trust it.
                PrivacyLine(state.primaryAddress)
            },
            toggle = {
                BroadcastToggleButton(
                    running = state.running,
                    onStart = start,
                    onStop = { broadcaster?.requestStop() },
                )
            },
        )
    }
}

/**
 * The picture, how to reach it, and the button, one under another or in two columns.
 *
 * One layout that does both, not one of each. Settings opening beside this screen takes it from
 * two columns to one, and with a layout of each kind that was a new picture: black until its first
 * frame, and somewhere else from one moment to the next.
 *
 * The columns are not two equal halves. The picture is the job the parent is actually doing —
 * is this thing pointed at the right place and working — and the pairing rail is a fixed amount
 * of text and one code. Splitting the width evenly gave a 12" tablet a pairing card wider than a
 * phone screen with an address floating in the middle of it, and shrank the preview to make room
 * for the emptiness.
 */
@Composable
private fun CameraBody(
    wide: Boolean,
    gutter: Dp,
    picture: @Composable ColumnScope.() -> Unit,
    pairing: @Composable ColumnScope.() -> Unit,
    toggle: @Composable () -> Unit,
) {
    // The card and the button cross the picture on their way, so they go faint while they do.
    val moving = LocalRoomChange.current != null
    val strength = remember { Animatable(1f) }
    var wasWide by remember { mutableStateOf(wide) }
    LaunchedEffect(wide) {
        if (wasWide == wide) return@LaunchedEffect
        wasWide = wide
        if (moving) strength.animateTo(0f, tween(MOVE_MILLIS / 5))
        strength.animateTo(1f, tween(MOVE_MILLIS * 4 / 5, easing = LinearEasing))
    }
    val crossing = Modifier.movesWithRoom().graphicsLayer { alpha = strength.value }

    BoxWithConstraints(Modifier.fillMaxSize().rises()) {
        val viewport = maxHeight
        Layout(
            contents = listOf(
                { Column(content = picture) },
                { Column(crossing, content = pairing) },
                { Box(crossing, propagateMinConstraints = true) { toggle() } },
            ),
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        ) { (pictures, pairings, toggles), constraints ->
            val width = constraints.maxWidth
            val edge = gutter.roundToPx()
            val gap = Space.sm.roundToPx()
            if (wide) {
                val rail = Constraints.fixedWidth(RAIL_WIDTH.roundToPx())
                val card = pairings.first().measure(rail)
                val button = toggles.first().measure(rail)
                val top = Space.md.roundToPx()
                val height = maxOf(viewport.roundToPx(), top + card.height + gap + button.height + edge)
                val left = (width - edge * 2 - Space.xl.roundToPx() - rail.maxWidth).coerceAtLeast(0)
                val image = pictures.first().measure(Constraints.fixed(left, (height - edge).coerceAtLeast(0)))
                layout(width, height) {
                    image.place(edge, 0)
                    card.place(width - edge - card.width, top)
                    // At the bottom of the rail rather than under the card. It is the one
                    // destructive control on the screen, and putting distance between it and
                    // the things a parent taps while pairing is the point.
                    button.place(width - edge - button.width, height - edge - button.height)
                }
            } else {
                val column = Constraints.fixedWidth((width - edge * 2).coerceAtLeast(0))
                val image = pictures.first().measure(column)
                val card = pairings.first().measure(column)
                val button = toggles.first().measure(column)
                val cardTop = image.height + gap
                val buttonTop = cardTop + card.height + gap
                val height = buttonTop + button.height + Space.xl.roundToPx()
                // Fills the screen when it is shorter, or it would be centred on it.
                layout(width, maxOf(height, constraints.minHeight)) {
                    image.place(edge, 0)
                    card.place(edge, cardTop)
                    button.place(edge, buttonTop)
                }
            }
        }
    }
}

@Composable
private fun CameraHeader(
    deviceName: String,
    actionLabel: String,
    onAction: () -> Unit,
    night: Boolean,
    onNightChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(top = Space.xs, bottom = Space.xs)) {
        RoleHeader(Role.CAMERA) {
            TextButton(
                onClick = onAction,
                // Blueberry, not marigold. Marigold means live and healthy; a header action is
                // neither, and the default TextButton reaches for `primary` on its own.
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.secondary,
                ),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = ACTION_TEXT),
                    fontWeight = FontWeight.Bold,
                )
            }
            // Beside the existing action rather than buried in Settings: the room goes dark
            // while the parent is standing in it, which is the moment they need this, and it is
            // not the moment to go looking for a settings screen.
            MoonButton(night = night, onNightChanged = onNightChanged)
        }
        // This camera's identity — the same mark the discovered row and the live-view bar carry,
        // so a parent recognises the device before reading it.
        Row(
            Modifier.rises().padding(top = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconPlate(
                icon = BmpIcons.Crib,
                fill = BmpTheme.tints.lemon.fill,
                contentColor = BmpTheme.tints.lemon.glyph,
                size = PlateSize.small,
            )
            Spacer(Modifier.width(Space.xs))
            Text(
                text = deviceName,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = NAME_TEXT),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The picture, its status, and who is watching it. */
@Composable
private fun PreviewBlock(
    frames: Flow<ByteArray>?,
    state: BroadcastState,
    available: Boolean,
    resolved: Boolean,
    cameraGranted: Boolean,
    window: WindowClass,
    modifier: Modifier = Modifier,
) {
    // 16:9 until the first frame proves otherwise — it is what the capture preset asks for.
    // Saved, so coming back from Settings lands on the shape it left.
    var aspect by rememberSaveable { mutableStateOf(DEFAULT_PREVIEW_ASPECT) }
    // A running server is not a running picture. Until a frame has actually been decoded the
    // chip says "Starting" rather than "Broadcasting", because amber here means the parent
    // stops checking — and this is precisely the window where there is nothing to see.
    var hasFrame by remember { mutableStateOf(false) }

    // Stopping puts the picture away.
    //
    // The frame view keeps the last bitmap it decoded on purpose — a stream that pauses for a
    // second is not a stream that has ended, and blanking on every hiccup looks like a fault.
    // Stopping the broadcast is the other case: the camera is closed, nothing is being sent,
    // and a still of the nursery left on screen is the app showing a picture it is no longer
    // taking. That is the one lie this app cannot tell, so the frames are cut at the source
    // here, which resets the view's own state with them.
    LaunchedEffect(state.running) {
        if (!state.running) hasFrame = false
    }
    val liveFrames = frames?.takeIf { state.running }

    // Constraints are unbounded inside a vertical scroll, so the window is the only thing
    // that can say how tall is too tall. Floored so the first, unmeasured pass does not
    // collapse the box to nothing and back.
    val maxHeight = (windowHeight() * PREVIEW_MAX_HEIGHT_FRACTION)
        .coerceAtLeast(PREVIEW_MIN_HEIGHT)

    Spacer(Modifier.height(Space.md))

    // Level with the card beside it, when there is one.
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .movesWithRoom()
                .heightIn(max = if (window == WindowClass.EXPANDED) Dp.Infinity else maxHeight)
                // Deliberately no fillMaxWidth: that would fix the width and leave
                // aspectRatio no room to shrink it for a portrait frame, which is the case
                // this exists to handle. A phone held upright streams upright, uncropped.
                .aspectRatio(aspect, matchHeightConstraintsFirst = aspect < 1f)
                .shared(Shared.Preview)
                .clip(MaterialTheme.shapes.large)
                .border(CARD_BORDER, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                // The only dark surface on a day screen, and deliberately so: a nursery at
                // night is dark, and a picture of it letterboxed onto white would put more
                // light on the parent's face than the picture itself carries information.
                .background(PREVIEW_GROUND),
            contentAlignment = Alignment.Center,
        ) {
            // The same frames the viewers receive, so what the parent sees here is exactly
            // what is going out.
            JpegFrameView(
                frames = liveFrames,
                contentDescription = "Self preview",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onAspectRatio = {
                    aspect = it
                    hasFrame = true
                },
                placeholder = {
                    val prose = when {
                        !available -> "This device cannot broadcast"
                        !resolved -> "The system is asking for camera and microphone access."
                        !cameraGranted -> "Camera access is off"
                        // The camera is closed until the parent says otherwise, so there is
                        // nothing to show and nothing wrong. Says which button, because the
                        // one that starts it is at the bottom of a scrolling screen.
                        !state.running -> "Press Start broadcasting to open the camera"
                        else -> null
                    }
                    if (prose != null) {
                        Text(
                            text = prose,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PREVIEW_GROUND_TEXT,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = Space.xl),
                        )
                    } else {
                        // A label, not a spinner. The judder this used to have was the
                        // double start, not slow capture, so there is nothing here worth
                        // animating in a dark room.
                        SectionLabel("First frame pending")
                    }
                },
            )

            // On the picture rather than in a card: whether this thing is actually
            // broadcasting is the one question the screen exists to answer.
            val (label, tone) = broadcastStatus(available, resolved, cameraGranted, hasFrame, state)
            val chipInset = when {
                // An upright picture beside the settings is not much wider than the word.
                aspect < 1f -> Space.xs
                window.isCompact -> Space.sm
                else -> Space.md
            }
            StatusChip(
                label = label,
                tone = tone,
                modifier = Modifier.align(Alignment.TopStart).padding(chipInset),
            )

            // Printed at zero too. A pill that disappears makes "nobody has connected"
            // look identical to "the count is broken", and zero is a fact worth stating.
            //
            // Along the bottom rather than opposite the status chip. A phone filming a cot in
            // portrait gives this box a 9:16 picture inside it, and two pills on one row of
            // that width overlap — "Nobody watching" was sitting on top of "Broadcasting",
            // hiding the one line on the screen that says the thing is working.
            if (state.running) {
                OverlayPill(
                    text = when (state.viewerCount) {
                        0 -> "Nobody watching"
                        1 -> "1 watching"
                        else -> "${state.viewerCount} watching"
                    },
                    modifier = Modifier.align(Alignment.BottomStart).padding(chipInset),
                )
            }
        }
    }
    if (window.atLeastMedium) Spacer(Modifier.height(Space.xs))
}

/**
 * The standing offer to grant camera and microphone access.
 *
 * Only once the system has actually answered, so it does not flash up underneath its own
 * dialog. Which of the two is missing decides the sentence, because "we need the camera" is
 * a lie on a device that has the camera and not the microphone — and a parent who is told
 * the wrong thing goes looking in the wrong place.
 */
@Composable
private fun CapturePermissionNotice(permissions: CapturePermissions) {
    if (!permissions.resolved || !permissions.needsRequest) return

    val explanation = when {
        !permissions.cameraGranted && !permissions.microphoneGranted ->
            "This device is the camera, so it needs the camera and the microphone to send " +
                "video and sound to your other devices. Nothing is recorded and nothing " +
                "leaves your WiFi."
        !permissions.cameraGranted ->
            "Sound is going out, but there is no picture without camera access. Nothing is " +
                "recorded and nothing leaves your WiFi."
        else ->
            "There is a picture, but no sound without microphone access — and on Android 14 " +
                "and later, capture stops altogether when the screen goes off without it."
    }

    Spacer(Modifier.height(Space.sm))
    PermissionNotice(
        icon = BmpIcons.Camera,
        title = if (permissions.blocked) "Turn access back on" else "Allow camera and sound",
        explanation = explanation,
        blocked = permissions.blocked,
        onRequest = permissions::request,
        onOpenSettings = permissions::openSettings,
    )
}

@Composable
private fun AdvisoryBlock(
    available: Boolean,
    resolved: Boolean,
    cameraGranted: Boolean,
    state: BroadcastState,
) {
    // Only when there is something to do about it. A line of prose repeating what the chip
    // already said is a line the parent learns to skip past.
    val advice = when {
        !available -> "This device cannot broadcast."
        !resolved -> null
        // The notice above is already saying this, with a button attached and without
        // guessing which half is missing. This line used to promise that "sound is still
        // going out" whenever the camera was off, which is a lie on a device where the
        // parent refused both — and it is the reassuring half of the sentence, so it is
        // the half they remember.
        !cameraGranted -> null
        // Only a real one. With the camera merely refused the test pattern is a permission
        // problem wearing a hardware problem's clothes, and sending a parent looking for a
        // broken lens is worse than saying nothing.
        state.syntheticVideo ->
            "This device has no working camera. Viewers get a test pattern, so sound and " +
                "pairing can still be checked."
        else -> null
    } ?: return

    Spacer(Modifier.height(Space.sm))
    Text(
        text = advice,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * The fault, and the way out of it.
 *
 * A port already in use is the one broadcast failure a parent can fix from this screen —
 * usually a second copy of the app left running on the same device — so it is the one that
 * carries an action rather than an instruction. Naming the next port in the button means the
 * fix is one tap, not a trip into settings to guess a number.
 */
@Composable
private fun PortConflictBanner(state: BroadcastState, broadcaster: Broadcaster?) {
    val problem = state.lastError ?: return
    Surface(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(Modifier.padding(Space.md)) {
            Text(
                text = problem,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            if (state.portUnavailable && broadcaster != null) {
                val alternate = state.alternatePort
                TextButton(
                    onClick = { broadcaster.retryOnPort(alternate) },
                    modifier = Modifier.heightIn(min = Touch.min),
                ) {
                    Text(
                        text = "Broadcast on $alternate instead",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(Space.sm))
}

/** Address and code — everything the other device needs. */
@Composable
private fun PairCard(state: BroadcastState, window: WindowClass) {
    // LocalClipboard, its replacement, takes a ClipEntry — and ClipEntry has no common
    // constructor in Compose Multiplatform 1.11: it wraps a ClipData on Android and a
    // Transferable on the JVM, so there is nothing to build one from in shared code.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val address = state.primaryAddress

    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(COPIED_VISIBLE_MILLIS)
        copied = false
    }

    SectionCard(
        title = "Pair another device",
        icon = BmpIcons.Footprint,
    ) {
        if (address == null) {
            Text(
                // Three different silences. Off air there is no address to give yet. With the port taken there is nothing to wait for
                // and saying so stops the parent watching the card; otherwise the address is
                // withheld rather than guessed at — a 169.254 address is private, so the old
                // filter accepted it, but nothing on the WiFi can reach one, and offering it
                // hands the viewer an address that can only refuse.
                text = when {
                    state.portUnavailable -> "No address yet"
                    state.running -> "Waiting for the network…"
                    else -> "The address and code appear here once you start broadcasting."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }

        val pairing = "$address:${state.port}"
        Row(
            Modifier.fillMaxWidth().heightIn(min = Touch.min),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                // The port is set back rather than hidden. It is almost always 8080 and
                // almost never the part that matters, but a parent reading the address
                // aloud across a landing needs it there when it is not.
                text = buildAnnotatedString {
                    append(address)
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                        append(":${state.port}")
                    }
                },
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = ADDRESS_TEXT,
                ),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                // Smaller before shorter. Cut off, 47821 read as 478, which is a port too.
                autoSize = TextAutoSize.StepBased(ADDRESS_SMALLEST, ADDRESS_TEXT, 1.sp),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
            // Reading an address off one phone and typing it into another is the fallback
            // when the camera sits somewhere a code cannot be scanned.
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(pairing))
                    copied = true
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.secondary,
                ),
            ) {
                Text(
                    text = if (copied) "Copied" else "Copy",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = ACTION_TEXT),
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // A hairline, not a gap. The address and the code are two ways of handing over the
        // same string, and the rule is what says so.
        Spacer(Modifier.height(DIVIDER_GAP))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(DIVIDER_GAP))

        val scanHint = "Scan this from the other device, or type the address above."
        // Named, not nagged about: anyone on this WiFi who has the address can watch.
        val reachHint = "Anyone on this WiFi who knows the address can watch."

        if (window.isCompact) {
            // 96dp and no larger. A code only has to be big enough for the other phone held
            // beside it, and the width it does not take is the width the prose needs — a
            // code across most of the card left the sentence explaining it in a column two
            // words wide.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                QrCode(
                    content = PairingUri.build(address, state.port),
                    modifier = Modifier.size(PHONE_QR_SIZE),
                )
                Text(
                    text = scanHint,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = HINT_TEXT,
                        lineHeight = HINT_LINE,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                text = reachHint,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = HINT_TEXT,
                    lineHeight = HINT_LINE,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // On a tablet the code is a fixed 150dp — sized to be scanned from across the
            // room, which is the whole reason the QR route exists, and not one pixel more.
            // Scaling it with the card instead produced a code the size of a coaster with a
            // column of dead space beside it; the prose belongs in that space.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                QrCode(
                    content = PairingUri.build(address, state.port),
                    modifier = Modifier.size(TABLET_QR_SIZE),
                )
                Column(Modifier.weight(1f)) {
                    Text(scanHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Space.sm))
                    Text(reachHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun broadcastStatus(
    available: Boolean,
    resolved: Boolean,
    cameraGranted: Boolean,
    hasFrame: Boolean,
    state: BroadcastState,
): Pair<String, StatusTone> = when {
    !available -> "Unavailable" to StatusTone.FAULT
    state.lastError != null -> "Stopped" to StatusTone.FAULT
    !resolved -> "Waiting for permission" to StatusTone.WAITING
    state.syntheticVideo -> "Test pattern" to StatusTone.DEGRADED
    state.running && !cameraGranted -> "Sound only" to StatusTone.DEGRADED
    // Server up, no picture yet. Amber is reserved for live and healthy, and a camera with
    // no first frame is neither.
    state.running && !hasFrame -> "Starting" to StatusTone.WAITING
    state.running -> "Broadcasting" to StatusTone.LIVE
    // Not a failure and not a wait — the parent has not pressed Start yet.
    else -> "Not broadcasting" to StatusTone.WAITING
}

private val NAME_TEXT = 16.sp
private val ACTION_TEXT = 13.sp
private val ADDRESS_TEXT = 23.sp
private val ADDRESS_SMALLEST = 11.sp
private val HINT_TEXT = 12.5.sp
private val HINT_LINE = 19.sp
private val DIVIDER_GAP = 14.dp
private val PHONE_QR_SIZE = 96.dp

/** The picture's ground, and the only dark surface the day scheme has. */
internal val PREVIEW_GROUND = Color(0xFF17181F)

/** Prose printed on that ground — cream, held back so it reads as chrome, not content. */
internal val PREVIEW_GROUND_TEXT = Color(0xFFB8B2A8)

private const val COPIED_VISIBLE_MILLIS = 1600L
private const val DEFAULT_PREVIEW_ASPECT = 16f / 9f
private val RAIL_WIDTH = 420.dp
private val TABLET_QR_SIZE = 150.dp
/**
 * How much of the window the self-preview may take.
 *
 * Was 0.48. Half the screen is more picture than this screen's job needs: the preview answers
 * "is it pointed at the cot and is it working", which a third of a phone screen answers just
 * as well — and the things underneath it, the pairing code and the address a parent is trying
 * to type into another device, were below the fold on every phone as a result.
 */
private const val PREVIEW_MAX_HEIGHT_FRACTION = 0.32f
private val PREVIEW_MIN_HEIGHT = 150.dp
