package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.game.GameInstrument
import com.jehutyx.apps.xpidermetal.core.game.GameLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameInstrumentTest {
    @Test
    fun `records of before are those of the whole song`() {
        for (level in GameLevel.entries) for (instrument in GameInstrument.entries) assertEquals(level to instrument, GameInstrument.ofRecord(instrument.recordOf(level)))
        assertEquals("HARD", GameInstrument.ALL.recordOf(GameLevel.HARD))
        assertNull(GameInstrument.ofRecord("HARD/TRIANGLE"))
        assertNull(GameInstrument.ofRecord("OTHER"))
    }
}
