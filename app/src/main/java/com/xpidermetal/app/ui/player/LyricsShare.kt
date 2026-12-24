package com.xpidermetal.app.ui.player

import android.content.Context
import android.content.Intent
import com.xpidermetal.app.R
import com.xpidermetal.app.core.model.ParsedLyrics
import com.xpidermetal.app.core.model.Track
import com.xpidermetal.app.core.util.LyricsText

/** The lyrics as plain text, without their times and under the name of the song. */
internal object LyricsShare {
    fun textOf(track: Track, lyrics: ParsedLyrics): String =
        "${track.title} · ${track.artist}\n\n${LyricsText.toPlain(lyrics.lines).trim()}"

    fun share(context: Context, track: Track, lyrics: ParsedLyrics) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "${track.title} · ${track.artist}")
            .putExtra(Intent.EXTRA_TEXT, textOf(track, lyrics))
        context.startActivity(Intent.createChooser(send, context.getString(R.string.lyrics_share)))
    }
}
