package com.hazemafaneh.babymonitorpro.di

import com.hazemafaneh.babymonitorpro.server.Broadcaster
import com.hazemafaneh.babymonitorpro.server.createBroadcaster
import com.hazemafaneh.babymonitorpro.store.AppSettings
import com.hazemafaneh.babymonitorpro.store.applyRemote
import com.hazemafaneh.babymonitorpro.store.KeyValueStore
import com.hazemafaneh.babymonitorpro.store.createKeyValueStore
import org.koin.dsl.module

val appModule = module {
    single<KeyValueStore> { createKeyValueStore() }
    single { AppSettings(get()) }

    // One broadcaster for the whole app, deliberately.
    //
    // createBroadcaster() builds a new KtorBroadcaster every call, so a per-screen
    // `remember { createBroadcaster() }` gave the camera screen and its settings screen two
    // different instances: the settings screen would then drive a broadcaster that owns no
    // camera and no socket, and restarting it would collide with the real one on port 8080.
    // Named so the null on web stays expressible.
    single<BroadcasterHolder> {
        val settings = get<AppSettings>()
        val broadcaster = processBroadcaster?.apply {
            // A viewer changing this camera's settings writes them to this device, exactly as
            // if someone had walked in and changed them on the nursery phone itself.
            onRemoteSettings = { change -> settings.applyRemote(change) }
        }
        BroadcasterHolder(broadcaster)
    }
}

/**
 * One per *process*, which is longer than one per Koin.
 *
 * Koin is started by the composition, so it is rebuilt whenever the activity is — but a
 * broadcast is kept alive by a foreground service and outlives the activity. Held only by
 * Koin, a parent who left the app and came back got a second broadcaster that knew nothing
 * of the first: the screen said "not broadcasting", Start said the port was taken, and
 * nothing in the app could stop the one still filming.
 */
private val processBroadcaster: Broadcaster? by lazy { createBroadcaster() }

/**
 * Wrapper so Koin can hold the null the browser returns — `single<Broadcaster?>` is not a
 * resolvable type, and the web build genuinely has no broadcaster to give.
 */
class BroadcasterHolder(val broadcaster: Broadcaster?)
