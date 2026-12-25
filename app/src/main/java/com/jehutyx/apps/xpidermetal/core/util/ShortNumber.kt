package com.jehutyx.apps.xpidermetal.core.util

import java.text.DecimalFormatSymbols
import java.util.Locale

/** "2K" for 2,009 and "12.3K" for 12,345. Never more than there are, so it is not rounded up. */
object ShortNumber {
    fun of(number: Int, locale: Locale): String {
        val (unit, suffix) = when {
            number >= 1_000_000 -> 1_000_000 to "M"
            number >= 1_000 -> 1_000 to "K"
            else -> return number.toString()
        }
        val tenth = number % unit / (unit / 10)
        val decimals = if (tenth == 0) "" else "${DecimalFormatSymbols.getInstance(locale).decimalSeparator}$tenth"
        return "${number / unit}$decimals$suffix"
    }
}
