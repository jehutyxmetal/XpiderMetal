package com.jehutyx.apps.xpidermetal.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.jehutyx.apps.xpidermetal.data.band.BandcampLinks
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val BANDCAMP_APP = "com.bandcamp.android"

/** Opens a page of Bandcamp in its app if it is installed, and otherwise in the browser. */
class BandcampOpener internal constructor(private val context: Context, private val links: BandcampLinks, private val scope: CoroutineScope) {
    private var job: Job? = null

    /**
     * The app doesn't take the address of every page, and has none for a band. Then it opens [album] in it, or else the first
     * record of the band, from where its profile is one touch away. Never the first screen of the app, which says nothing.
     *
     * @param name of the band, or of the album if [isAlbum]
     */
    fun open(url: String, name: String, isAlbum: Boolean = false, album: String = "") {
        if (job?.isActive == true) return
        val page = view(Uri.parse(url))
        if (!isInstalled()) {
            start(page)
            return
        }
        if (start(Intent(page).setPackage(BANDCAMP_APP))) return
        job = scope.launch {
            val record = links.appLinkOf(url, isAlbum, album)
            if (record != null && start(view(Uri.parse(record)).setPackage(BANDCAMP_APP))) return@launch
            val search = Uri.parse("https://bandcamp.com/search").buildUpon()
                .appendQueryParameter("q", name).appendQueryParameter("item_type", if (isAlbum) "a" else "b").build()
            start(view(search).setPackage(BANDCAMP_APP)) || start(page)
        }
    }

    private fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(BANDCAMP_APP, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun view(address: Uri) = Intent(Intent.ACTION_VIEW, address).addCategory(Intent.CATEGORY_BROWSABLE)
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface BandcampEntryPoint {
    fun links(): BandcampLinks
}

@Composable
fun rememberBandcampOpener(): BandcampOpener {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) {
        BandcampOpener(context, EntryPointAccessors.fromApplication(context.applicationContext, BandcampEntryPoint::class.java).links(), scope)
    }
}
