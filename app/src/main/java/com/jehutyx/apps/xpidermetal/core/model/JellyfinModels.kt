package com.jehutyx.apps.xpidermetal.core.model

import kotlinx.serialization.Serializable

/** Whether a song of this phone is also in Jellyfin. From less to more certain. */
enum class JellyfinMatch {
    NONE,

    /** The same song, but on another album, with another length or with another title. */
    POSSIBLE,
    SAME
}

/** What the server lets this user do. Only decides what the app offers: the server checks it again. */
@Serializable
data class JellyfinPermissions(
    val isAdministrator: Boolean = false,
    val canPlay: Boolean = false,
    val canDownload: Boolean = false,
    val canManageLyrics: Boolean = false,
    /** Lets the server convert songs, to use less data. */
    val canConvert: Boolean = true
)

@Serializable
data class JellyfinAccount(
    val serverUrl: String,
    val serverName: String,
    val serverVersion: String,
    val userId: String,
    val userName: String,
    /** Empty once the server stopped accepting it: the user has to sign in again. */
    val accessToken: String,
    val permissions: JellyfinPermissions = JellyfinPermissions(),
    /** Tells this server from any other that answers at the same address in another network. */
    val serverId: String = "",
    /** Another address of the same server, for when [serverUrl] doesn't answer. */
    val awayUrl: String = ""
) {
    val isSignedIn: Boolean get() = accessToken.isNotEmpty()

    // Keeps the token out of logs and crash reports
    override fun toString(): String = "JellyfinAccount($userName@$serverUrl, signedIn=$isSignedIn)"
}
