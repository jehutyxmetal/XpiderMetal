package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.ShortNumber
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ShortNumberTest {
    @Test
    fun shortensFromAThousand() {
        val expected = mapOf(
            0 to "0", 999 to "999", 1000 to "1K", 2009 to "2K", 2150 to "2.1K", 12_345 to "12.3K", 999_999 to "999.9K", 1_250_000 to "1.2M"
        )
        expected.forEach { (number, text) -> assertEquals(text, ShortNumber.of(number, Locale.US)) }
        assertEquals("2,1K", ShortNumber.of(2150, Locale("es", "ES")))
    }
}
