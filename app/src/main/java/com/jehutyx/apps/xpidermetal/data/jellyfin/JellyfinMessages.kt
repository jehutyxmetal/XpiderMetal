package com.jehutyx.apps.xpidermetal.data.jellyfin

import com.jehutyx.apps.xpidermetal.R
import com.jehutyx.apps.xpidermetal.core.util.AppStrings

/** What to tell the user when the server can't be used. */
object JellyfinMessages {
    fun describe(strings: AppStrings, e: JellyfinException): String = when (e.failure) {
        JellyfinFailure.OTHER_SERVER -> strings.get(R.string.jellyfin_error_other_server)
        JellyfinFailure.INVALID_URL -> strings.get(R.string.jellyfin_error_url)
        JellyfinFailure.INSECURE_URL -> strings.get(R.string.jellyfin_error_insecure)
        JellyfinFailure.UNREACHABLE -> strings.get(R.string.jellyfin_error_unreachable)
        JellyfinFailure.CERTIFICATE -> strings.get(R.string.jellyfin_error_certificate)
        JellyfinFailure.NOT_JELLYFIN -> strings.get(R.string.jellyfin_error_not_jellyfin)
        JellyfinFailure.REDIRECTED -> strings.get(R.string.jellyfin_error_redirected, e.detail)
        JellyfinFailure.WRONG_CREDENTIALS -> strings.get(R.string.jellyfin_error_credentials)
        JellyfinFailure.SIGNED_OUT -> strings.get(R.string.jellyfin_error_signed_out)
        JellyfinFailure.NOT_ALLOWED -> strings.get(R.string.jellyfin_error_not_allowed)
        JellyfinFailure.SERVER_ERROR -> strings.get(R.string.jellyfin_error_server, e.detail)
    }
}
