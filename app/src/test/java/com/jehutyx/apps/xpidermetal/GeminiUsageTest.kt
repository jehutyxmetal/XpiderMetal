package com.jehutyx.apps.xpidermetal

import com.jehutyx.apps.xpidermetal.core.model.GeminiUsage
import com.jehutyx.apps.xpidermetal.core.model.GeminiUsageTotals
import com.jehutyx.apps.xpidermetal.data.ai.GeminiUsageReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeminiUsageTest {
    private fun read(usage: String) = GeminiUsageReader.read("""{"candidates":[],"usageMetadata":$usage}""")

    @Test
    fun whatTheModelThinksIsOutput() {
        val usage = read(
            """{"promptTokenCount":7000,"cachedContentTokenCount":500,"candidatesTokenCount":900,"thoughtsTokenCount":100,
            "totalTokenCount":8000,"promptTokensDetails":[{"modality":"AUDIO","tokenCount":6500}]}"""
        )
        assertEquals(GeminiUsage(7_000, 1_000, 8_000), usage)
    }

    @Test
    fun whatAToolReadsIsInput() {
        assertEquals(GeminiUsage(15, 2, 17), read("""{"promptTokenCount":10,"toolUsePromptTokenCount":5,"candidatesTokenCount":2,"totalTokenCount":17}"""))
    }

    @Test
    fun someCountsCanBeMissing() {
        // A blocked answer has no output
        assertEquals(GeminiUsage(12, 0, 12), read("""{"promptTokenCount":12,"totalTokenCount":12}"""))
        assertEquals(GeminiUsage(12, 3, 15), read("""{"promptTokenCount":12,"candidatesTokenCount":3}"""))
    }

    @Test
    fun anAnswerWithoutUsageIsNotZeroTokens() {
        assertNull(GeminiUsageReader.read("""{"candidates":[]}"""))
        assertNull(read("{}"))
        assertNull(read("null"))
        assertNull(read("""{"promptTokenCount":"many"}"""))
        assertNull(GeminiUsageReader.read(""))
        assertNull(GeminiUsageReader.read("<html>"))
    }

    @Test
    fun addsEachRequestAndKeepsTheLastOne() {
        val totals = GeminiUsageTotals()
            .plus(GeminiUsage(3_000_000_000, 5, 3_000_000_005), nowMs = 100)
            .plus(GeminiUsage(10, 2, 12), nowMs = 200)
        assertEquals(GeminiUsageTotals(2, GeminiUsage(3_000_000_010, 7, 3_000_000_017), GeminiUsage(10, 2, 12), sinceMs = 100), totals)
    }
}
