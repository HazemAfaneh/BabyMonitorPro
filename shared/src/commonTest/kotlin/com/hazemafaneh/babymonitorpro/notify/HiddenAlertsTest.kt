package com.hazemafaneh.babymonitorpro.notify

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class HiddenAlertsTest {

    private fun warning(
        alertsWanted: Boolean = true,
        soundAvailable: Boolean = true,
        soundOn: Boolean = false,
        soundWillStop: Boolean = false,
    ) = hiddenAlertsWarning(alertsWanted, soundAvailable, soundOn, soundWillStop)

    @Test
    fun warnsWheneverHidingTheAppWouldStopTheAlerts() {
        assertContains(assertNotNull(warning()), "Turn the sound on")
        assertContains(assertNotNull(warning(soundOn = true, soundWillStop = true)), "turns off again")
    }

    @Test
    fun doesNotSuggestSoundTheCameraCannotSend() {
        // On or off makes no difference: there is nothing to play.
        for (on in listOf(true, false)) {
            assertContains(assertNotNull(warning(soundAvailable = false, soundOn = on)), "sends no sound")
        }
    }

    @Test
    fun staysQuietWhenThereIsNothingToWarnAbout() {
        assertNull(warning(soundOn = true))
        assertNull(warning(alertsWanted = false))
    }
}
