package com.jehutyx.apps.xpidermetal.core.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Which songs were heard each day, the most recent one first and each only once a day. */
object ListeningDays {
    /** [plays] are ids of songs with the moment when they began, in any order. */
    fun of(plays: List<Pair<Long, Long>>, zone: ZoneId): Map<LocalDate, List<Long>> =
        plays.sortedByDescending { it.second }
            .groupBy({ Instant.ofEpochMilli(it.second).atZone(zone).toLocalDate() }, { it.first })
            .mapValues { (_, ids) -> ids.distinct() }
}
