package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.util.TagCase
import org.junit.Assert.assertEquals
import org.junit.Test

class TagCaseTest {
    @Test
    fun `every word`() {
        assertEquals("Fear Of The Dark", TagCase.WORDS.apply("fear of the dark"))
        assertEquals("Raining Blood", TagCase.WORDS.apply("RAINING BLOOD"))
        assertEquals("Don't Break The Oath", TagCase.WORDS.apply("don't break the oath"))
        assertEquals("Ángel De La Muerte (En Vivo)", TagCase.WORDS.apply("ángel de la muerte (en vivo)"))
    }

    @Test
    fun `what is on purpose stays`() {
        assertEquals("AC/DC Live", TagCase.WORDS.apply("AC/DC live"))
        assertEquals("Led Zeppelin IV", TagCase.WORDS.apply("led zeppelin iv"))
        assertEquals("2nd Hand", TagCase.WORDS.apply("2nd hand"))
    }

    @Test
    fun `only the first word`() {
        assertEquals("Fear of the dark", TagCase.SENTENCE.apply("FEAR OF THE DARK"))
        assertEquals("¿Quién eres?", TagCase.SENTENCE.apply("¿quién eres?"))
    }

    @Test
    fun `all the letters`() {
        assertEquals("MOTÖRHEAD", TagCase.UPPER.apply("Motörhead"))
        assertEquals("motörhead", TagCase.LOWER.apply("Motörhead"))
    }
}
