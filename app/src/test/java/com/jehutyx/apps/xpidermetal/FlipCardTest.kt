package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.ui.player.restingAngle
import org.junit.Assert.assertEquals
import org.junit.Test

class FlipCardTest {

    @Test
    fun aButtonTurnsHalfWay() {
        assertEquals(180f, restingAngle(0f, flipped = true), 0f)
    }

    @Test
    fun itGoesOnTowardsWhereTheFingerTurnedIt() {
        assertEquals(180f, restingAngle(70f, flipped = true), 0f)
        assertEquals(-180f, restingAngle(-70f, flipped = true), 0f)
        assertEquals(360f, restingAngle(250f, flipped = false), 0f)
        assertEquals(0f, restingAngle(110f, flipped = false), 0f)
    }

    @Test
    fun aShortDragGoesBack() {
        assertEquals(0f, restingAngle(40f, flipped = false), 0f)
        assertEquals(180f, restingAngle(150f, flipped = true), 0f)
    }
}
