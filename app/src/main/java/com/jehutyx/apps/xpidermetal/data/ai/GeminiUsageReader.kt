package com.jehutyx.apps.xpidermetal.data.ai

import com.jehutyx.apps.xpidermetal.core.model.GeminiUsage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Reads the `usageMetadata` of an answer: https://ai.google.dev/api/generate-content#UsageMetadata */
object GeminiUsageReader {
    /** Null if the answer doesn't tell it, so that it is not taken for a request without tokens. */
    fun read(answer: String): GeminiUsage? = runCatching {
        val usage = Json.parseToJsonElement(answer).jsonObject["usageMetadata"]!!.jsonObject
        fun count(name: String): Long? = usage[name]?.jsonPrimitive?.longOrNull?.takeIf { it >= 0 }
        // The cached ones are already in the prompt
        val input = listOfNotNull(count("promptTokenCount"), count("toolUsePromptTokenCount"))
        val output = listOfNotNull(count("candidatesTokenCount"), count("thoughtsTokenCount"))
        val total = count("totalTokenCount")
        if (input.isEmpty() && output.isEmpty() && total == null) return null
        GeminiUsage(input.sum(), output.sum(), total ?: (input.sum() + output.sum()))
    }.getOrNull()
}
