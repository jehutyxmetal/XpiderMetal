package com.jehutyx.apps.xpidermetal.core.model

import kotlinx.serialization.Serializable

/** A folder of the server with music, organized as artist/album/song. */
@Serializable
data class SftpLibrary(
    val name: String,
    val path: String,
    /** The same folder as Jellyfin sees it, which is another one inside Docker. Empty if not known. */
    val jellyfinPath: String = ""
)

/** How to put files in the server where Jellyfin runs. Stored encrypted: it has the password or the key. */
@Serializable
data class SftpAccount(
    val host: String,
    val port: Int = 22,
    /** Another address of the same server, for when [host] doesn't answer. */
    val awayHost: String = "",
    val userName: String,
    /** One of the two is used: the key if there is one. */
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    /** The key the user accepted, in base 64. Any other means that it is not the same server. */
    val hostKey: String = "",
    val libraries: List<SftpLibrary> = emptyList()
) {
    // Keeps the secrets out of logs and crash reports
    override fun toString(): String = "SftpAccount($userName@$host:$port)"
}
