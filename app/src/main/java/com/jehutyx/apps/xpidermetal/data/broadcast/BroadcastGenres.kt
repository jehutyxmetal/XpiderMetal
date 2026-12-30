package com.jehutyx.apps.xpidermetal.data.broadcast

import androidx.annotation.StringRes
import com.jehutyx.apps.xpidermetal.R

/**
 * The genres that go first, which are what this app is about.
 *
 * @property radioTag what the stations write. The directory also finds it inside a longer one: "metal" has all kinds of metal
 * @property podcastTerm what is searched for. Null where there are too few podcasts about it
 * @property spanishTerm what finds podcasts in Spanish about it. Null where there is too little in Spanish
 */
enum class HeavyGenre(val label: String, val radioTag: String, val podcastTerm: String?, val spanishTerm: String? = null) {
    METAL("Metal", "metal", "metal music", "metal en español"),
    HEAVY_METAL("Heavy Metal", "heavy metal", "heavy metal", "heavy metal español"),
    ROCK("Rock", "rock", "rock music", "historia del rock"),
    HARD_ROCK("Hard Rock", "hard rock", "hard rock", "hard rock español"),
    CLASSIC_ROCK("Classic Rock", "classic rock", "classic rock"),
    THRASH("Thrash Metal", "thrash", null, "thrash metal español"),
    DEATH("Death Metal", "death metal", "death metal", "death metal español"),
    BLACK("Black Metal", "black metal", "black metal", "black metal español"),
    POWER("Power Metal", "power metal", null),
    PROGRESSIVE("Progressive", "progressive", "progressive rock"),
    DOOM("Doom Metal", "doom", null),
    METALCORE("Metalcore", "metalcore", null),
    NU_METAL("Nu Metal", "nu metal", null),
    GOTHIC("Gothic", "gothic", null),
    FOLK_METAL("Folk Metal", "folk metal", null),
    INDUSTRIAL("Industrial", "industrial", null),
    STONER("Stoner Rock", "stoner", null),
    ALTERNATIVE("Alternative Rock", "alternative rock", "alternative rock", "rock alternativo español"),
    GRUNGE("Grunge", "grunge", "grunge"),
    PUNK("Punk", "punk", "punk rock", "punk rock español"),
    ROCK_EN_ESPANOL("Rock en español", "rock en español", "rock en español", "rock en español"),
    METAL_EN_ESPANOL("Metal en español", "metal en español", "metal en español");

    companion object {
        /** All but the last ones, which the stations hardly write. */
        val ofRadio: List<HeavyGenre> = entries - METAL_EN_ESPANOL
        val ofPodcasts: List<HeavyGenre> = entries.filter { it.podcastTerm != null }
        val inSpanish: List<HeavyGenre> = entries.filter { it.spanishTerm != null }
    }
}

/** The categories of the directory of podcasts, each with its number there. */
enum class PodcastCategory(val id: Int, @StringRes val label: Int) {
    MUSIC(1310, R.string.podcast_music),
    COMEDY(1303, R.string.podcast_comedy),
    TRUE_CRIME(1488, R.string.podcast_true_crime),
    NEWS(1489, R.string.podcast_news),
    SOCIETY(1324, R.string.podcast_society),
    HISTORY(1487, R.string.podcast_history),
    SCIENCE(1533, R.string.podcast_science),
    TECHNOLOGY(1318, R.string.podcast_technology),
    EDUCATION(1304, R.string.podcast_education),
    ARTS(1301, R.string.podcast_arts),
    TV_FILM(1309, R.string.podcast_tv_film),
    FICTION(1483, R.string.podcast_fiction),
    SPORTS(1545, R.string.podcast_sports),
    LEISURE(1502, R.string.podcast_leisure),
    HEALTH(1512, R.string.podcast_health),
    BUSINESS(1321, R.string.podcast_business),
    KIDS(1305, R.string.podcast_kids),
    RELIGION(1314, R.string.podcast_religion),
    GOVERNMENT(1511, R.string.podcast_government)
}
