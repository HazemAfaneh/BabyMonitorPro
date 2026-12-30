package com.hazemafaneh.babymonitorpro

import com.hazemafaneh.babymonitorpro.ui.nav.darkToDark
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.ui.nav.MOVE_MILLIS
import kotlinx.coroutines.delay
import com.hazemafaneh.babymonitorpro.ui.nav.staysOnScreen
import com.hazemafaneh.babymonitorpro.ui.layout.MIN_TWO_PANE_HEIGHT
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.hazemafaneh.babymonitorpro.core.DeepLinks
import com.hazemafaneh.babymonitorpro.core.Role
import com.hazemafaneh.babymonitorpro.core.isTelevision
import com.hazemafaneh.babymonitorpro.di.appModule
import com.hazemafaneh.babymonitorpro.discovery.Lan
import com.hazemafaneh.babymonitorpro.store.AppSettings
import com.hazemafaneh.babymonitorpro.store.StartupRole
import com.hazemafaneh.babymonitorpro.ui.SystemBars
import com.hazemafaneh.babymonitorpro.ui.layout.listSplit
import com.hazemafaneh.babymonitorpro.ui.layout.rememberFold
import com.hazemafaneh.babymonitorpro.ui.layout.settingsSplit
import com.hazemafaneh.babymonitorpro.ui.layout.windowHeight
import com.hazemafaneh.babymonitorpro.ui.layout.windowWidth
import com.hazemafaneh.babymonitorpro.ui.nav.LocalSharedScope
import com.hazemafaneh.babymonitorpro.ui.nav.Pane
import com.hazemafaneh.babymonitorpro.ui.nav.Screen
import com.hazemafaneh.babymonitorpro.ui.nav.TwoPaneStrategy
import com.hazemafaneh.babymonitorpro.ui.nav.leave
import com.hazemafaneh.babymonitorpro.ui.nav.open
import com.hazemafaneh.babymonitorpro.ui.nav.screenChange
import com.hazemafaneh.babymonitorpro.ui.nav.screenState
import com.hazemafaneh.babymonitorpro.ui.screens.CameraScreen
import com.hazemafaneh.babymonitorpro.ui.screens.FindCameraScreen
import com.hazemafaneh.babymonitorpro.ui.screens.HomeScreen
import com.hazemafaneh.babymonitorpro.ui.screens.LiveViewScreen
import com.hazemafaneh.babymonitorpro.ui.screens.SettingsScreen
import com.hazemafaneh.babymonitorpro.ui.theme.BabyMonitorTheme
import com.hazemafaneh.babymonitorpro.ui.theme.LocalReducedMotion
import com.hazemafaneh.babymonitorpro.ui.video.videoRendersBehindUi
import com.hazemafaneh.babymonitorpro.watch.WatchHolder
import com.hazemafaneh.babymonitorpro.watch.WatchSession
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject
import org.koin.dsl.koinConfiguration

@Composable
fun App() {
    KoinApplication(koinConfiguration { modules(appModule) }) {
        val settings = koinInject<AppSettings>()

        // Night, as one boolean the parent sets with the moon button and nothing else sets
        // for them. It used to be two — a preference that armed it, and a settle timer that
        // decided it was actually night six seconds after the last touch — and that pair was
        // wrong in both directions: it dimmed the screen while a parent was still reading
        // the pairing address, and it brightened the whole room the instant a sleeve
        // brushed the phone.
        //
        // Held here rather than in the broadcast state on purpose. The nursery phone is in a
        // dark room and the kitchen tablet is not; sharing this flag would let whichever
        // device was touched last decide for both.
        var night by remember { mutableStateOf(settings.nightMode) }
        val setNight: (Boolean) -> Unit = { on ->
            night = on
            settings.nightMode = on
        }

        BabyMonitorTheme(night = night) {
            val backStack = rememberNavBackStack(screenState, Screen.Home)
            val watching = viewModel { WatchHolder() }

            // Opened by an alert or by the device's standing job rather than by a tap, or the same
            // screen in another layout. Nobody asked for a transition there, and in the first case
            // somebody is waiting for the picture. Over as soon as the change is: the next one is
            // a tap like any other, and what it moves has to be in place beforehand.
            var hurry by remember { mutableStateOf(false) }
            LaunchedEffect(hurry) {
                if (hurry) {
                    delay(MOVE_MILLIS.toLong())
                    hurry = false
                }
            }
            fun open(screen: Screen) {
                hurry = false
                backStack.open(screen)
            }
            fun leave(screen: Screen) {
                hurry = false
                backStack.leave(screen)
            }

            // The connection follows the back stack rather than the screen, so that swapping the
            // layout under a live view does not touch it.
            val live = backStack.lastOrNull() as? Screen.Live
            // The picture alone, on a device with room for the camera list beside it.
            var fullScreen by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(live) {
                if (live == null) fullScreen = false
                if (live == null) watching.close() else watching.open(live.endpoint, settings)
            }

            // A television has the width and not the pointer: two panes there is two places for the
            // remote to be lost in. In the browser the picture is a page element rather than part
            // of this layout, and cannot be framed by it.
            val fold = rememberFold()
            val roomForTwo = !isTelevision && !videoRendersBehindUi
            val listSplit = if (roomForTwo) listSplit(windowWidth(), windowHeight(), fold) else null
            val settingsSplit =
                if (isTelevision) null else settingsSplit(windowWidth(), windowHeight(), fold)
            val listUnderneath = backStack.getOrNull(backStack.lastIndex - 1) == Screen.Find
            val besideList = live != null && listUnderneath && listSplit != null && !fullScreen
            val panes = TwoPaneStrategy(
                window = DpSize(windowWidth(), windowHeight()),
                list = listSplit.takeIf { !fullScreen },
                settings = settingsSplit,
            )

            // Folded, unfolded, or the list put away.
            val layout = Triple(listSplit == null, settingsSplit == null, fullScreen && live != null)
            var lastLayout by remember { mutableStateOf(layout) }
            if (layout != lastLayout) {
                // Unless the picture went at the same time, which is somebody going back.
                if (live != null || layout.third == lastLayout.third) hurry = true
                lastLayout = layout
            }

            // A picture on its own is black behind the clock whichever scheme is on.
            SystemBars(darkIcons = !night && (live == null || besideList))

            // A tapped alert notification, or a bmpro:// link handed over by the OS. It can
            // arrive before this composition exists — the tap may be what launched the
            // process — so it is parked in DeepLinks and picked up here whenever we come up.
            val pending by DeepLinks.pending.collectAsState()
            LaunchedEffect(pending) {
                val request = pending ?: return@LaunchedEffect
                // A link can come from any app or web page, so it is held to the same rule as
                // an address typed by hand.
                if (!Lan.isLocalHost(request.endpoint.host)) {
                    DeepLinks.consume()
                    return@LaunchedEffect
                }
                DeepLinks.consume()
                // Before the screen, so the sound is on from the first moment rather than from
                // whenever the live view gets round to asking.
                watching.open(request.endpoint, settings, listen = request.autoAudio)
                hurry = true
                backStack.open(Screen.Live(request.endpoint))
            }

            // The device's standing job, if it has one.
            //
            // Once, on the first composition, and never again: this is about opening the app,
            // not about every recomposition. A deep link wins — an alert being tapped is a
            // more specific instruction than a preference set last week — so it is checked
            // first and the effect simply stands down.
            // Snapshotted before any effect runs, not read inside one.
            //
            // Both this and the deep-link handler start on the first composition, and the
            // deep-link handler *consumes* the pending link as it navigates. Reading the
            // pending value inside this effect was therefore a race it lost roughly always:
            // the link opened the live view, this saw an empty pending and pushed Find on
            // top of it. A tapped alert ended up showing the camera list.
            val arrivedByLink = remember { DeepLinks.pending.value != null }

            // Saved, because the back stack is: an activity rebuilt by the system comes back on
            // the screen it was on, and must not have the startup screen pushed over it.
            var startupHandled by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                if (startupHandled) return@LaunchedEffect
                startupHandled = true
                if (arrivedByLink) return@LaunchedEffect
                hurry = settings.startupRole != StartupRole.ASK
                when (settings.startupRole) {
                    StartupRole.ASK -> Unit
                    StartupRole.CAMERA -> backStack.open(Screen.Camera)
                    StartupRole.VIEWER -> backStack.open(Screen.Find)
                }
            }

            val still = hurry || isTelevision || LocalReducedMotion.current
            // Painted, because screens fade into one another and what is behind them shows through
            // half way: the launch theme's yellow, at full brightness, in a dark room.
            SharedTransitionLayout(Modifier.background(MaterialTheme.colorScheme.background)) {
                CompositionLocalProvider(LocalSharedScope provides if (still) null else this) {
                    NavDisplay(
                        backStack = backStack,
                        onBack = {
                            hurry = false
                            if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                        },
                        sceneStrategies = listOf(panes),
                        transitionSpec = {
                            // Out of the scanner, which is dark already.
                            val scanned = live?.endpoint?.source == CameraEndpoint.Source.QR
                            val cut = still || staysOnScreen()
                            if (scanned && !cut) darkToDark() else screenChange(cut)
                        },
                        popTransitionSpec = { screenChange(still || staysOnScreen()) },
                        predictivePopTransitionSpec = { screenChange(still || staysOnScreen()) },
                        entryProvider = entryProvider {
                            entry<Screen.Home> {
                                // As it was on arrival. Picking a role changes it, and the badge would
                                // hop to the other card just as that card starts to move.
                                val lastRole = remember { settings.lastRole }
                                HomeScreen(
                                    lastRole = lastRole,
                                    night = night,
                                    onNightChanged = setNight,
                                    onPick = { role ->
                                        settings.lastRole = role
                                        open(if (role == Role.CAMERA) Screen.Camera else Screen.Find)
                                    },
                                    // Already home: stopping the broadcast from the Settings tab has
                                    // nowhere to navigate to.
                                    onStop = {},
                                )
                            }

                            entry<Screen.Camera>(metadata = Pane.CAMERA.metadata) {
                                CameraScreen(
                                    night = night,
                                    onNightChanged = setNight,
                                    // No onStop: stopping is a toggle on the screen itself, and it
                                    // leaves the parent where they were rather than throwing them back
                                    // to the role picker.
                                    onSettings = { open(Screen.CameraSettings) },
                                )
                            }

                            entry<Screen.CameraSettings>(metadata = Pane.SETTINGS.metadata) {
                                SettingsScreen(
                                    night = night,
                                    onNightChanged = setNight,
                                    onBack = { leave(Screen.CameraSettings) },
                                    // Back to the camera screen, which now shows an idle camera and a
                                    // Start button — rather than all the way out to the role picker.
                                    onStop = { leave(Screen.CameraSettings) },
                                    // Beside the camera screen the picture is already there, and
                                    // a phone on its side has no height to hold it.
                                    showPreview = settingsSplit == null && !isTelevision &&
                                        windowHeight() >= MIN_TWO_PANE_HEIGHT,
                                )
                            }

                            entry<Screen.Find>(metadata = Pane.CAMERA_LIST.metadata) {
                                FindCameraScreen(
                                    onConnect = { open(Screen.Live(it)) },
                                    onBack = { leave(Screen.Find) },
                                    // Only while it is beside the picture. On its way out, on a phone, it should
                                    // leave looking the way it did when it was tapped.
                                    watching = live?.endpoint.takeIf { besideList },
                                )
                            }

                            entry<Screen.Live>(metadata = Pane.PICTURE.metadata) { key ->
                                // Kept after the session closes, because this screen is still on its way
                                // out when that happens.
                                // The same goes for how it was laid out: it leaves looking as it did.
                                var beside by remember { mutableStateOf(besideList) }
                                var listToShow by remember { mutableStateOf(false) }
                                if (live?.endpoint?.id == key.endpoint.id) {
                                    beside = besideList
                                    listToShow = listUnderneath && listSplit != null
                                }
                                var shown by remember { mutableStateOf<WatchSession?>(null) }
                                val current = watching.session
                                if (current != null && current.endpoint.id == key.endpoint.id) shown = current
                                val session = shown
                                if (session == null) {
                                    Box(Modifier.fillMaxSize().background(Color.Black))
                                } else {
                                    LiveViewScreen(
                                        session = session,
                                        night = night,
                                        onNightChanged = setNight,
                                        onBack = { leave(key) },
                                        besideList = beside,
                                        onToggleFullScreen = if (listToShow) {
                                            { fullScreen = !fullScreen }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
