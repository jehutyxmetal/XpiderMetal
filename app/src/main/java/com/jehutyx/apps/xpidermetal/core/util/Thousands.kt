package com.jehutyx.apps.xpidermetal.core.util

import java.text.DecimalFormatSymbols
import java.util.Locale

/** With the separator of the thousands, also in numbers of four digits, which Spanish usually writes without it. */
fun Long.withThousands(locale: Locale = Locale.getDefault()): String {
    val digits = toString().removePrefix("-")
    val grouped = digits.reversed().chunked(3).joinToString(DecimalFormatSymbols.getInstance(locale).groupingSeparator.toString()).reversed()
    return if (this < 0) "-$grouped" else grouped
}

fun Int.withThousands(locale: Locale = Locale.getDefault()): String = toLong().withThousands(locale)
