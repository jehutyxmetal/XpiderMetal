package com.jehutyx.apps.xpidermetal.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

private const val BANDCAMP_APP = "com.bandcamp.android"

/**
 * In the app of Bandcamp if it is installed: the page itself, or else the search of [name], because the app doesn't take
 * every link. Otherwise in the browser. Never the first screen of the app, which says nothing about the band.
 */
fun openInBandcamp(context: Context, url: String, name: String, isAlbum: Boolean = false) {
    val page = view(Uri.parse(url))
    val search = view(
        Uri.parse("https://bandcamp.com/search").buildUpon()
            .appendQueryParameter("q", name).appendQueryParameter("item_type", if (isAlbum) "a" else "b").build()
    )
    for (option in listOf(Intent(page).setPackage(BANDCAMP_APP), search.setPackage(BANDCAMP_APP), page)) {
        try {
            return context.startActivity(option)
        } catch (_: ActivityNotFoundException) {
            // The next one
        }
    }
}

private fun view(address: Uri) = Intent(Intent.ACTION_VIEW, address).addCategory(Intent.CATEGORY_BROWSABLE)
