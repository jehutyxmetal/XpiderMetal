package com.xpidermetal.app.core.model

import kotlinx.serialization.Serializable

/** What the server lets this user do. Only decides what the app offers: the server checks it again. */
@Serializable
data class JellyfinPermissions(
    val isAdministrator: Boolean = false,
    val canPlay: Boolean = false,
    val canDownload: Boolean = false,
    val canManageLyrics: Boolean = false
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
    val permissions: JellyfinPermissions = JellyfinPermissions()
) {
    val isSignedIn: Boolean get() = accessToken.isNotEmpty()

    // Keeps the token out of logs and crash reports
    override fun toString(): String = "JellyfinAccount($userName@$serverUrl, signedIn=$isSignedIn)"
}
