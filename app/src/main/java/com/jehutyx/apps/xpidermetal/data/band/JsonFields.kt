package com.jehutyx.apps.xpidermetal.data.band

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal val lenientJson = Json { ignoreUnknownKeys = true }

/** Null also when it is blank or not a text. */
internal fun JsonObject.textOrNull(key: String): String? =
    (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
