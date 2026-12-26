package com.jehutyx.apps.xpidermetal.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

private const val BANDCAMP_APP = "com.bandcamp.android"

/** In the app of Bandcamp if it is installed, on its first screen when it doesn't take the link, and otherwise in the browser. */
fun openInBandcamp(context: Context, url: String) {
    val page = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
    val options = listOfNotNull(
        Intent(page).setPackage(BANDCAMP_APP),
        context.packageManager.getLaunchIntentForPackage(BANDCAMP_APP),
        page
    )
    for (option in options) {
        try {
            return context.startActivity(option)
        } catch (_: ActivityNotFoundException) {
            // The next one
        }
    }
}
