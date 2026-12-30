package com.hazemafaneh.babymonitorpro.notify

/**
 * What to tell a parent whose alerts would stop once this app is off the screen, or null when
 * they would not. Only for platforms where sound is what keeps the app alive; see
 * `BackgroundAccess.alertsNeedSoundWhenHidden`.
 *
 * Said while the picture is up, because that is the last moment it helps: a parent who locks
 * the phone and hears nothing takes it for a quiet night.
 *
 * [soundWillStop] is sound an alert switched on and the app will switch off again. It counts
 * as no sound at all, since the phone may well be locked by the time it stops.
 */
fun hiddenAlertsWarning(
    alertsWanted: Boolean,
    soundAvailable: Boolean,
    soundOn: Boolean,
    soundWillStop: Boolean,
): String? = when {
    !alertsWanted -> null
    !soundAvailable ->
        "Keep this screen open. This camera sends no sound, so alerts stop if you lock this " +
            "device or leave the app."
    !soundOn ->
        "Alerts stop if you lock this device or leave the app. Turn the sound on, or keep " +
            "this screen open."
    soundWillStop ->
        "The sound turns off again once the room is quiet. Keep this screen open, or alerts " +
            "will stop with it."
    else -> null
}
