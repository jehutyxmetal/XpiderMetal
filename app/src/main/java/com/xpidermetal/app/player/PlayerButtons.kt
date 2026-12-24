package com.xpidermetal.app.player

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import com.xpidermetal.app.R
import com.xpidermetal.app.core.util.AppStrings

/** The buttons that the notification and the car show next to the ones of any player. */
object PlayerButtons {
    val FAVORITE = SessionCommand("com.xpidermetal.app.FAVORITE", Bundle.EMPTY)
    val CLOSE = SessionCommand("com.xpidermetal.app.CLOSE", Bundle.EMPTY)
    val SHUFFLE = SessionCommand("com.xpidermetal.app.SHUFFLE", Bundle.EMPTY)

    /**
     * Since Android 13 its notification only has room for the first two, so the shuffle is just in the car.
     * They don't say which of the usual icons they are, since Android would then draw its own instead of the dots.
     */
    @OptIn(UnstableApi::class)
    fun of(isFavorite: Boolean, isShuffled: Boolean, strings: AppStrings): List<CommandButton> = listOf(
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
            .build()
    )
}
