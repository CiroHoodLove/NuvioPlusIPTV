package com.nuvio.tv.livetv.sports

/**
 * League logos checked by hand (each image was opened and looked at), used instead of what the feeds carry, because
 * the feeds are wrong for them: ESPN has only a generic ball for most rugby leagues and TheSportsDB's Ligue 1
 * badge is a solid blue block. These leagues are shown with their own artwork and colours, never tinted white.
 *
 * Nothing here is bundled: every address is the logo's own host. Licences differ per file (see the v8.4 notes):
 * TheSportsDB's free key and the two fair-use Wikipedia files are for personal and test builds, not a store release.
 */
internal object SportsLeagueLogos {
    private const val WIKI = "https://commons.wikimedia.org/wiki/Special:FilePath/"

    val OVERRIDES: Map<String, String> = mapOf(
        // Ligue 1: the logo (the TheSportsDB badge for it is a blank block).
        "soccer/fra.1" to "https://r2.thesportsdb.com/images/media/league/logo/pp71fp1719637991.png",
        // Bundesliga: the current badge, to be fitted inside its circle, never cropped.
        "soccer/ger.1" to "https://r2.thesportsdb.com/images/media/league/badge/teqh1b1679952008.png",
        // Tennis: ATP is white artwork (for dark cards), WTA is purple.
        "tennis/atp" to "https://r2.thesportsdb.com/images/media/league/badge/q7aej51769857150.png",
        "tennis/wta" to "https://r2.thesportsdb.com/images/media/league/logo/zo0s0r1783855031.png",
        // Rugby.
        "rugby/180659" to "https://a.espncdn.com/guid/3c68c9b2-7e7c-3a78-9f96-cb954d22809d/logos/default-dark.png", // Six Nations
        "rugby/17567" to WIKI + "2026%20Nations%20Championship%20Text%20Logo.svg?width=500", // Nations Championship
        "rugby/270559" to WIKI + "Top%2014%20Logo.svg?width=500", // Top 14
        "rugby/244293" to "https://upload.wikimedia.org/wikipedia/commons/2/21/The-Rugby-Championship-logo.jpg", // The Rugby Championship
        "rugby/270555" to WIKI + "CurrieCuplogo.png?width=500", // Currie Cup
        "rugby/242041" to "https://upload.wikimedia.org/wikipedia/en/2/25/Super_Rugby_Pacific_logo.png", // Super Rugby Pacific (fair use)
        "rugby/270557" to WIKI + "United%20Rugby%20Championship%20logo.png?width=500", // URC (dark navy)
        "rugby/271937" to WIKI + "InvestecChampionsCupLogo.svg?width=500", // Champions Cup (dark navy, fair use)
        "rugby/289262" to WIKI + "Major%20League%20Rugby%20wordmark.svg?width=900", // MLR (wide: needs the width)
    )

    /** Dark artwork that disappears on a dark card: it sits on a light disc. */
    val NEEDS_LIGHT_DISC: Set<String> = setOf("rugby/270557", "rugby/271937", "rugby/267979")

    /** Leagues shown with their original artwork (no white tint, no cutting out of a symbol). */
    fun showsOriginal(leagueId: String): Boolean = leagueId in OVERRIDES

    /**
     * ESPN's rugby leagues without a real logo of their own get a generic ball from the feed. That ball is not a logo:
     * these leagues show their short name instead.
     */
    fun feedLogoIsGeneric(leagueId: String): Boolean = leagueId.startsWith("rugby/") && leagueId !in OVERRIDES
}
