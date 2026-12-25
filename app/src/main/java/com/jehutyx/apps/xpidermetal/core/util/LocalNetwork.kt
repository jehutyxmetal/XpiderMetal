package com.jehutyx.apps.xpidermetal.core.util

object LocalNetwork {
    private val LOCAL_SUFFIXES = listOf(
        ".local", ".lan", ".home", ".internal", ".home.arpa",
        ".ts.net" // Tailscale names: the tunnel encrypts them, and it only publishes them over HTTPS
    )

    /** True for hosts reached without crossing the internet, the only ones where plain HTTP is acceptable. */
    fun isLocalHost(host: String): Boolean {
        val name = host.lowercase().removeSurrounding("[", "]")
        if (':' in name) {
            return name == "::1" || name.startsWith("fe80:") || name.startsWith("fc") || name.startsWith("fd")
        }
        val octets = name.split('.').map { it.toIntOrNull() }
        if (octets.size == 4 && octets.all { it != null && it in 0..255 }) {
            val a = octets[0]!!
            val b = octets[1]!!
            return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) ||
                (a == 169 && b == 254) || (a == 100 && b in 64..127) // last one: Tailscale and similar
        }
        return '.' !in name || LOCAL_SUFFIXES.any(name::endsWith)
    }
}
