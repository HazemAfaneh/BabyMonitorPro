package com.hazemafaneh.babymonitorpro.ui

import androidx.compose.ui.unit.dp
import com.hazemafaneh.babymonitorpro.ui.layout.Crease
import com.hazemafaneh.babymonitorpro.ui.layout.Fold
import com.hazemafaneh.babymonitorpro.ui.layout.Split
import com.hazemafaneh.babymonitorpro.ui.layout.listSplit
import com.hazemafaneh.babymonitorpro.ui.layout.settingsSplit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FoldTest {

    private val flat = Fold()

    @Test
    fun aPhoneShowsOneScreenWhicheverWayItIsHeld() {
        for ((width, height) in listOf(411.dp to 914.dp, 914.dp to 411.dp)) {
            assertNull(listSplit(width, height, flat))
            assertNull(settingsSplit(width, height, flat))
        }
    }

    @Test
    fun anUnfoldedPhoneAndATabletShowTwo() {
        for ((width, height) in listOf(841.dp to 701.dp, 701.dp to 841.dp, 1280.dp to 800.dp)) {
            val split = assertNotNull(listSplit(width, height, flat))
            assertEquals(true, width - split.first >= 400.dp)
        }
        assertEquals(Split(640.dp, 0.dp), settingsSplit(1280.dp, 800.dp, flat))
    }

    @Test
    fun panesMeetAtAHalfOpenHinge() {
        val book = Fold(book = Crease(410.dp, 430.dp))
        assertEquals(Split(410.dp, 20.dp), listSplit(841.dp, 701.dp, book))
        assertEquals(Split(410.dp, 20.dp), settingsSplit(841.dp, 701.dp, book))
    }

    @Test
    fun standingOnATableThePictureHasTheTopHalfToItself() {
        val standing = Fold(standing = Crease(350.dp, 350.dp))
        assertNull(listSplit(841.dp, 701.dp, standing))
        assertNull(settingsSplit(841.dp, 701.dp, standing))
    }
}
