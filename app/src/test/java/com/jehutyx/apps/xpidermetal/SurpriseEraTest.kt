package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.SurpriseEra
import org.junit.Assert.assertEquals
import org.junit.Test

class SurpriseEraTest {
    @Test
    fun noYearBelongsToTwoErasAndUnknownYearsToNone() {
        val dated = SurpriseEra.entries.mapNotNull { it.years }
        (1..2039).forEach { year -> assert(dated.count { year in it } <= 1) { "$year" } }
        assertEquals(0, dated.count { 0 in it })
        // And there are no gaps
        assertEquals((1..2039).toList(), dated.flatten())
    }
}
