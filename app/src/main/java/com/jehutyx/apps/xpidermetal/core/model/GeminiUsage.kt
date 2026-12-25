package com.jehutyx.apps.xpidermetal.core.model

/** The tokens of one request, as Gemini tells them. */
data class GeminiUsage(
    val input: Long,
    /** With what the model thought, which is not in the answer but also counts as output. */
    val output: Long,
    val total: Long
)

/** What this phone has used since [sinceMs]. */
data class GeminiUsageTotals(
    val requests: Int = 0,
    val tokens: GeminiUsage = GeminiUsage(0L, 0L, 0L),
    val last: GeminiUsage? = null,
    val sinceMs: Long = 0L
) {
    fun plus(usage: GeminiUsage, nowMs: Long): GeminiUsageTotals = GeminiUsageTotals(
        requests = requests + 1,
        tokens = GeminiUsage(tokens.input + usage.input, tokens.output + usage.output, tokens.total + usage.total),
        last = usage,
        sinceMs = if (requests == 0) nowMs else sinceMs
    )
}
