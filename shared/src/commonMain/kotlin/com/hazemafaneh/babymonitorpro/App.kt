package com.hazemafaneh.babymonitorpro

import com.hazemafaneh.babymonitorpro.ui.SystemBars
import androidx.navigation.compose.currentBackStackEntryAsState
import com.hazemafaneh.babymonitorpro.discovery.Lan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.core.DeepLinks
import com.hazemafaneh.babymonitorpro.core.Role
import com.hazemafaneh.babymonitorpro.di.appModule
import com.hazemafaneh.babymonitorpro.store.AppSettings
import com.hazemafaneh.babymonitorpro.store.StartupRole
import com.hazemafaneh.babymonitorpro.ui.Routes
import com.hazemafaneh.babymonitorpro.ui.screens.CameraScreen
import com.hazemafaneh.babymonitorpro.ui.screens.FindCameraScreen
import com.hazemafaneh.babymonitorpro.ui.screens.HomeScreen
import com.hazemafaneh.babymonitorpro.ui.screens.LiveViewScreen
import com.hazemafaneh.babymonitorpro.ui.screens.SettingsScreen
import com.hazemafaneh.babymonitorpro.ui.theme.BabyMonitorTheme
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

        // The endpoint being watched is held here rather than encoded into the route:
        // it keeps navigation free of URL escaping for device names.
        var target by remember { mutableStateOf<Watch?>(null) }
        var opened by remember { mutableIntStateOf(0) }

        BabyMonitorTheme(night = night) {
            val navController = rememberNavController()

            // The live view is black behind the clock whichever scheme is on.
            val entry by navController.currentBackStackEntryAsState()
            SystemBars(darkIcons = !night && entry?.destination?.route != Routes.LIVE)

            // Only from the screen that asked. A double tap on Back used to pop twice, and the
            // second one took the home screen with it — leaving a blank window and no way out.
            fun backFrom(route: String) {
                if (navController.currentDestination?.route == route) navController.popBackStack()
            }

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
                target = Watch(request.endpoint, request.autoAudio, ++opened)
                DeepLinks.consume()
                // singleTop, because this is the alarm path and it repeats. Every tapped
                // alert notification arrives here, and without it each tap pushed a second
                // live view on top of the first: two pictures drawn over each other with
                // two status chips, and — the part that does not show up in a screenshot —
                // two MJPEG streams, two control channels and two audio players running at
                // once off one camera. The endpoint lives in [target] rather than the route,
                // so reusing the entry still switches cameras.
                navController.navigate(Routes.LIVE) { launchSingleTop = true }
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
                when (settings.startupRole) {
                    StartupRole.ASK -> Unit
                    StartupRole.CAMERA -> navController.navigate(Routes.CAMERA)
                    StartupRole.VIEWER -> navController.navigate(Routes.FIND)
                }
            }

            NavHost(navController = navController, startDestination = Routes.ROLE) {
                composable(Routes.ROLE) {
                    HomeScreen(
                        lastRole = settings.lastRole,
                        night = night,
                        onNightChanged = setNight,
                        onPick = { role ->
                            settings.lastRole = role
                            navController.navigate(
                                if (role == Role.CAMERA) Routes.CAMERA else Routes.FIND
                            ) { launchSingleTop = true }
                        },
                        // Already home: stopping the broadcast from the Settings tab has
                        // nowhere to navigate to, and popping the only entry would leave an
                        // empty back stack.
                        onStop = {},
                    )
                }

                composable(Routes.CAMERA) {
                    CameraScreen(
                        night = night,
                        onNightChanged = setNight,
                        // No onStop: stopping is a toggle on the screen itself now, and it
                        // leaves the parent where they were rather than throwing them back
                        // to the role picker.
                        onSettings = {
                            navController.navigate(Routes.CAMERA_SETTINGS) { launchSingleTop = true }
                        },
                    )
                }

                composable(Routes.CAMERA_SETTINGS) {
                    SettingsScreen(
                        night = night,
                        onNightChanged = setNight,
                        onBack = { backFrom(Routes.CAMERA_SETTINGS) },
                        // Back to the camera screen, which now shows an idle camera and a
                        // Start button — rather than all the way out to the role picker.
                        onStop = { backFrom(Routes.CAMERA_SETTINGS) },
                    )
                }

                composable(Routes.FIND) {
                    FindCameraScreen(
                        onConnect = { endpoint ->
                            target = Watch(endpoint, autoAudio = false, opened = ++opened)
                            navController.navigate(Routes.LIVE) { launchSingleTop = true }
                        },
                        onBack = { backFrom(Routes.FIND) },
                    )
                }

                composable(Routes.LIVE) {
                    val current = target
                    if (current == null) {
                        // Nothing selected (process restart landed here) — go back.
                        LaunchedEffect(Unit) { backFrom(Routes.LIVE) }
                    } else {
                        LiveViewScreen(
                            endpoint = current.endpoint,
                            autoAudio = current.autoAudio,
                            opened = current.opened,
                            night = night,
                            onNightChanged = setNight,
                            onBack = { backFrom(Routes.LIVE) },
                        )
                    }
                }
            }
        }
    }
}

/** What the live view needs, kept out of the route so names need no escaping. */
private data class Watch(
    val endpoint: CameraEndpoint,
    val autoAudio: Boolean,
    /** Counts openings, so a second alert tapped for the same camera is still an event. */
    val opened: Int,
)
