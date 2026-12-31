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
        "porntrex.com", "hqporner.com", "thumbzilla.com", "tube8.com",
        "drtuber.com", "nuvid.com", "vporn.com", "empflix.com",
        "sunporno.com", "porndig.com", "fapster.xxx", "xhcdn.com",
        "phncdn.com", "redtube.com", "txxx.com", "upornia.com",
        "hotmovs.com", "anysex.com", "sexvid.xxx", "porn00.org",
        // DNS-over-HTTPS endpoints: blocking these forces browsers back
        // to system DNS, which this filter controls.
        "dns.google", "cloudflare-dns.com", "mozilla.cloudflare-dns.com",
        "chrome.cloudflare-dns.com", "security.cloudflare-dns.com",
        "family.cloudflare-dns.com", "one.one.one.one", "dns.quad9.net",
        "doh.opendns.com", "doh.familyshield.opendns.com",
        "familyshield.opendns.com", "dns.nextdns.io",
        "doh.cleanbrowsing.org", "adult-filter-dns.cleanbrowsing.org",
        "family-filter-dns.cleanbrowsing.org", "dns.adguard-dns.com",
        "dns.adguard.com", "dns-unfiltered.adguard.com", "doh.dns.sb",
        "dns.alidns.com", "doh.pub", "dns.twnic.tw", "doh.360.cn"
    )

    // Strong adult words anywhere inside a label.
    private val KEYWORDS = listOf(
        "porn", "xxx", "hentai", "xvideos", "xnxx", "pornhub",
        "sexvideos", "adultvideos", "erotic", "camgirl", "nudegirls",
        "fap", "milf", "brazzers", "onlyfans", "chaturbate"
    )
    // Weaker words only as a whole token (avoids blocking e.g. essex.ac.uk).
    private val TOKEN_KEYWORDS = setOf(
        "sex", "adult", "nude", "nudes", "cam", "cams", "escort",
        "escorts", "fetish", "hardcore", "nsfw", "sexy"
    )

    fun isBlocked(domain: String): Boolean {
        val d = domain.lowercase().trimEnd('.')
        if (BLOCKED.any { d == it || d.endsWith(".$it") }) return true
        val labels = d.split('.')
        if (labels.any { label -> KEYWORDS.any { label.contains(it) } }) return true
        val tokens = labels.flatMap { it.split('-', '_') }
        return tokens.any { it in TOKEN_KEYWORDS }
    }
}
