package com.jehutyx.apps.xpidermetal.core.model

import java.time.LocalDate

/** The one that is born in that year. Null for a year that has none. */
fun SurpriseEra.Companion.bornIn(year: Int): SurpriseEra? = SurpriseEra.entries.find { it.years?.contains(year) == true }

/** Those of February 29 celebrate on the 28th when there is no other. */
fun isBirthday(birthday: LocalDate, today: LocalDate): Boolean = birthday.withYear(today.year) == today && birthday < today

fun ageOn(birthday: LocalDate, today: LocalDate): Int = birthday.until(today).years
