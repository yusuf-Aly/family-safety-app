package com.nextgen.familysafety

/**
 * Starter blocklist. Full list lives in assets/blocklist.txt (one domain per line);
 * this built-in set keeps the filter working even before assets are expanded.
 * Matching is suffix-based: blocking instagram.com also blocks www.instagram.com.
 */
object Blocklist {
    private val BLOCKED = setOf(
        // Social
        "instagram.com", "cdninstagram.com", "facebook.com", "fb.com",
        "messenger.com", "twitter.com", "x.com", "threads.net",
        "snapchat.com", "tiktok.com",
        // Adult (starter set — expand from a public family-filter list)
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com",
        "redtube.com", "youporn.com", "brazzers.com", "onlyfans.com"
    )

    fun isBlocked(domain: String): Boolean {
        val d = domain.lowercase().trimEnd('.')
        return BLOCKED.any { d == it || d.endsWith(".$it") }
    }
}
