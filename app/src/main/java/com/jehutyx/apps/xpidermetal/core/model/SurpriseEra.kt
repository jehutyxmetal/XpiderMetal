package com.jehutyx.apps.xpidermetal.core.model

/** Choices of "Surprise me!": by the generation born when the song was released. */
enum class SurpriseEra(val years: IntRange?) {
    ANYTHING(null),
    DINOSAUR(1..1927),
    SILENT(1928..1945),
    BOOMER(1946..1964),
    GEN_X(1965..1980),
    MILLENNIAL(1981..1996),
    GEN_Z(1997..2012),
    ALPHA(2013..2024),
    BETA(2025..2039);

    /** Files without a year (0) only match [ANYTHING]. */
    fun matches(track: Track): Boolean = years == null || track.year in years

    companion object
}
