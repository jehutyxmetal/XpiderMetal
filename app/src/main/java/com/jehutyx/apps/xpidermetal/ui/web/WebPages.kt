package com.jehutyx.apps.xpidermetal.ui.web

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.compose.runtime.staticCompositionLocalOf
import com.jehutyx.apps.xpidermetal.R

/**
 * Opens a page in [WebScreen]. It is not the LocalUriHandler of Compose, because each dialog and sheet has its own one again,
 * which goes to the browser.
 */
val LocalWebPages = staticCompositionLocalOf<(String) -> Unit> { error("There is no navigation here") }

/**
 * In the browser of the user, as a tab over the app if it can, with the session that they already have there. Never in the app
 * of the website, although it asks for its links: the user wants to see the page, and the one of Bandcamp hangs with them.
 */
internal fun openInBrowser(context: Context, url: String) {
    val page = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
    // The app is chosen as for a page of no website in particular
    val anyPage = Intent(Intent.ACTION_VIEW, Uri.fromParts("https", "", null)).addCategory(Intent.CATEGORY_BROWSABLE)
    if (context.tryToStart(Intent(page).apply { selector = anyPage }) || context.tryToStart(page)) return
    Toast.makeText(context, R.string.share_no_app, Toast.LENGTH_SHORT).show()
}

/** In the app of the website. False if there is none, or if Android can't tell it from a browser. */
internal fun openInItsApp(context: Context, url: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
    return context.tryToStart(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
    )
}

private fun Context.tryToStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    // One that is not for other apps
    false
}
