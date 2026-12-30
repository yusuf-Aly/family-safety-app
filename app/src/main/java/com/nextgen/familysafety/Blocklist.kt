package com.nextgen.familysafety

/**
 * Domain blocklist for the website filter.
 * Matching is suffix-based: blocking instagram.com also blocks www.instagram.com.
 * Adult coverage mainly comes from the family-safe upstream DNS (1.1.1.3);
 * this list adds social sites, known adult sites, DNS-over-HTTPS bypass
 * endpoints, and obvious adult keywords in the domain name.
 */
object Blocklist {
    private val BLOCKED = setOf(
        // Social
        "instagram.com", "cdninstagram.com", "facebook.com", "fb.com",
        "messenger.com", "twitter.com", "x.com", "threads.net",
        "snapchat.com", "tiktok.com",
        // Adult (known sites; upstream family DNS covers the long tail)
        "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com",
        "redtube.com", "youporn.com", "brazzers.com", "onlyfans.com",
        "spankbang.com", "eporner.com", "tnaflix.com", "beeg.com",
        "motherless.com", "chaturbate.com", "stripchat.com",
        "livejasmin.com", "cam4.com", "myfreecams.com", "bongacams.com",
        "hentaihaven.xxx", "nhentai.net", "rule34.xxx", "e-hentai.org",
        // DNS-over-HTTPS endpoints: blocking these forces browsers back
        // to system DNS, which this filter controls.
        "dns.google", "cloudflare-dns.com", "mozilla.cloudflare-dns.com",
        "chrome.cloudflare-dns.com", "dns.quad9.net", "doh.opendns.com",
        "dns.nextdns.io", "doh.cleanbrowsing.org", "dns.adguard-dns.com"
    )

    // Obvious adult words as whole domain labels/tokens.
    private val KEYWORDS = listOf(
        "porn", "xxx", "hentai", "xvideos", "xnxx", "pornhub",
        "sexvideos", "adultvideos", "erotic", "camgirl", "nudegirls"
    )

    fun isBlocked(domain: String): Boolean {
        val d = domain.lowercase().trimEnd('.')
        if (BLOCKED.any { d == it || d.endsWith(".$it") }) return true
        val labels = d.split('.')
        return labels.any { label -> KEYWORDS.any { label.contains(it) } }
    }
}
