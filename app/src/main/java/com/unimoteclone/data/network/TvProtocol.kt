package com.unimoteclone.data.network

/**
 * The control protocol a TV speaks on the local network.
 *
 * Brand labels are kept human-friendly ("TCL Roku TV", "Android TV", ...) so
 * the protocol is derived from the label instead of being stored separately.
 */
enum class TvProtocol { SAMSUNG, LG, ROKU, ANDROID_TV }

/**
 * Maps a display brand label to the protocol that can control it.
 *
 *  - Samsung Tizen -> "Samsung"
 *  - LG webOS -> "LG"
 *  - Roku / Roku TV (incl. TCL, Hisense, ... Roku TVs) -> contains "Roku"
 *  - Android TV / Google TV (incl. TCL, Sony, Hisense, ...) -> everything else
 *
 * Discovery only ever produces those labels, so the fallback is Android TV.
 */
fun protocolForBrand(brand: String): TvProtocol = when {
    brand.contains("samsung", ignoreCase = true) -> TvProtocol.SAMSUNG
    brand.equals("LG", ignoreCase = true) || brand.startsWith("LG ", ignoreCase = true) -> TvProtocol.LG
    brand.contains("roku", ignoreCase = true) -> TvProtocol.ROKU
    else -> TvProtocol.ANDROID_TV
}
