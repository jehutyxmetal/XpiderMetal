package com.jehutyx.apps.xpidermetal.player

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.jehutyx.apps.xpidermetal.R
import androidx.media3.session.R as Media3R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings

/** The buttons that the notification and the car show next to the ones of any player. */
object PlayerButtons {
    val FAVORITE = SessionCommand("com.jehutyx.apps.xpidermetal.FAVORITE", Bundle.EMPTY)
    val VIS = SessionCommand("com.jehutyx.apps.xpidermetal.VIS", Bundle.EMPTY)
    val CLOSE = SessionCommand("com.jehutyx.apps.xpidermetal.CLOSE", Bundle.EMPTY)
    val SHUFFLE = SessionCommand("com.jehutyx.apps.xpidermetal.SHUFFLE", Bundle.EMPTY)
    val REWIND = SessionCommand("com.jehutyx.apps.xpidermetal.REWIND", Bundle.EMPTY)
    val FORWARD = SessionCommand("com.jehutyx.apps.xpidermetal.FORWARD", Bundle.EMPTY)

    /** An episode has nothing before or after, but it is long. */
    @OptIn(UnstableApi::class)
    fun ofEpisode(strings: AppStrings): List<CommandButton> = listOf(
        button(REWIND, Media3R.drawable.media3_icon_skip_back_15, strings.get(R.string.broadcast_rewind)),
        button(FORWARD, Media3R.drawable.media3_icon_skip_forward_30, strings.get(R.string.broadcast_forward)),
        button(CLOSE, R.drawable.ic_dots_close, strings.get(R.string.close_player))
    )

    @OptIn(UnstableApi::class)
    fun ofStation(isFavorite: Boolean, strings: AppStrings): List<CommandButton> = listOf(
        button(
            FAVORITE, if (isFavorite) R.drawable.ic_dots_favorite else R.drawable.ic_dots_favorite_border,
            strings.get(if (isFavorite) R.string.favorite_remove else R.string.favorite)
        ),
        button(CLOSE, R.drawable.ic_dots_close, strings.get(R.string.close_player))
    )

    @OptIn(UnstableApi::class)
    private fun button(command: SessionCommand, icon: Int, name: String): CommandButton =
        CommandButton.Builder().setSessionCommand(command).setIconResId(icon).setDisplayName(name).build()

    /**
     * Since Android 13 its notification only has room for the first two when there is a song before and after, which are the
     * favorite and closing it. The shuffle and the Very Important Songs are for the car.
     * They don't say which of the usual icons they are, since Android would then draw its own instead of the dots.
     */
    @OptIn(UnstableApi::class)
    fun of(isVis: Boolean, isFavorite: Boolean, isShuffled: Boolean, strings: AppStrings): List<CommandButton> = listOf(
        CommandButton.Builder()
            .setSessionCommand(FAVORITE)
            .setIconResId(if (isFavorite) R.drawable.ic_dots_favorite else R.drawable.ic_dots_favorite_border)
            .setDisplayName(strings.get(if (isFavorite) R.string.favorite_remove else R.string.favorite))
            .build(),
        CommandButton.Builder()
            .setSessionCommand(CLOSE)
            .setIconResId(R.drawable.ic_dots_close)
            .setDisplayName(strings.get(R.string.close_player))
            .build(),
        CommandButton.Builder()
            .setSessionCommand(SHUFFLE)
            .setIconResId(if (isShuffled) R.drawable.ic_dots_shuffle_on else R.drawable.ic_dots_shuffle_off)
            .setDisplayName(strings.get(R.string.shuffle))
            .build(),
        CommandButton.Builder()
            .setSessionCommand(VIS)
            .setIconResId(if (isVis) R.drawable.ic_dots_vis else R.drawable.ic_dots_vis_border)
            .setDisplayName(strings.get(if (isVis) R.string.vis_unmark else R.string.vis_mark))
            .build()
    )
}
