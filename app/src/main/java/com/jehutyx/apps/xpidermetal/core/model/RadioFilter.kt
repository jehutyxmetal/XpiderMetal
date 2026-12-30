package com.jehutyx.apps.xpidermetal.core.model

/** Which stations the user wants to see. Whatever is empty or 0 lets all of them through. */
data class RadioFilter(
    /** Two capital letters. */
    val countryCode: String = "",
    /** As the directory names it, in English. */
    val language: String = "",
    val minKbps: Int = 0
)
