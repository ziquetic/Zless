package com.ziquetic.zless.filter

import java.net.IDN
import java.net.MalformedURLException
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/**
 * Local URL rules, applied before the family DNS check.
 * Pure Kotlin (no Android imports) so it can be unit tested.
 */
object UrlPolicy {
    private const val SAFE_SEARCH_HOST = "safe.duckduckgo.com"
    const val SAFE_SEARCH_HOME = "https://$SAFE_SEARCH_HOST/?kp=1"

    enum class Reason { UNSUPPORTED, ADULT, SOCIAL, PROXY, SEARCH_ENGINE, AI_CHAT }

    sealed class Decision {
        data class Allow(val url: String, val host: String) : Decision()
        data class Redirect(val url: String) : Decision()
        data class Block(val reason: Reason) : Decision()
    }

    /** What the user typed: the URL to open, plus the search words if it was a search. */
    data class Typed(val url: String, val query: String?)

    private val adultTlds = setOf("xxx", "porn", "adult", "sex", "sexy", "casino", "bet", "poker")

    // Deliberately no plain "sex": it would block Sussex, Essex and sex-education pages.
    private val adultWords = listOf(
        "porn", "xxx", "hentai", "xvideos", "xnxx", "xhamster", "redtube",
        "onlyfans", "casino", "satta", "betting", "gambl"
    )

    // Platforms that carry 18+ content on an otherwise ordinary domain.
    private val socialHosts = listOf(
        "reddit.com", "redd.it", "x.com", "twitter.com", "twimg.com", "tumblr.com"
    )

    // Services that fetch another site for you and so get around the filter.
    private val proxyHosts = listOf(
        "translate.goog", "web.archive.org", "croxyproxy.com", "proxysite.com", "proxyium.com"
    )

    // Search engines whose safe search Zless cannot lock.
    private val otherSearchHosts = listOf(
        "bing.com", "search.yahoo.com", "search.brave.com", "startpage.com", "baidu.com",
        "qwant.com", "ecosia.org", "ask.com", "search.aol.com", "dogpile.com",
        "mojeek.com", "metager.org", "cse.google.com"
    )

    private val aiChatHosts = listOf("duck.ai")

    private val duckHosts = setOf(
        "duckduckgo.com", "www.duckduckgo.com", "start.duckduckgo.com",
        "html.duckduckgo.com", "lite.duckduckgo.com"
    )

    private val googleHost = Regex("^((www|images|m)\\.)?google\\.((com|co)\\.)?[a-z]{2,3}$")
    private val hostChars = Regex("^[a-z0-9_.-]+$")
    private val numericLabel = Regex("^(0x[0-9a-f]*|[0-9]+)$")
    private val typedDomain = Regex(
        "^[^\\s/?#:@\\\\]+\\.(\\p{L}{2,}|xn--[A-Za-z0-9-]+)\\.?(:\\d{1,5})?([/?#].*)?$"
    )

    fun fromInput(text: String): Typed? {
        val input = text.trim()
        if (input.isEmpty()) return null
        if (input.none { it.isWhitespace() }) {
            val lower = input.lowercase(Locale.ROOT)
            if (lower.startsWith("https://") || lower.startsWith("http://")) return Typed(input, null)
            if (typedDomain.matches(input)) return Typed("https://$input", null)
        }
        val query = cleanQuery(input)
        if (query.isEmpty()) return Typed(SAFE_SEARCH_HOME, null)
        return Typed(searchUrl(query), query)
    }

    fun searchUrl(query: String): String =
        "https://$SAFE_SEARCH_HOST/?q=" + URLEncoder.encode(query, "UTF-8") + "&kp=1"

    /** Returns the search words if [url] is a Zless search results page. */
    fun searchQueryOf(url: String): String? {
        val parsed = parse(url) ?: return null
        val host = normalizeHost(parsed.host) ?: return null
        if (host != SAFE_SEARCH_HOST && host !in duckHosts) return null
        if (parsed.path !in setOf("", "/", "/html/", "/lite/")) return null
        return params(parsed)["q"]?.takeIf { it.isNotBlank() }
    }

    /**
     * @param mainFrame true for the page itself, false for images, scripts, iframes and so on.
     * Search redirects only apply to the page itself.
     */
    fun evaluate(raw: String, mainFrame: Boolean): Decision {
        val url = parse(raw) ?: return Decision.Block(Reason.UNSUPPORTED)
        val scheme = url.protocol.lowercase(Locale.ROOT)
        if (scheme != "https" && scheme != "http") return Decision.Block(Reason.UNSUPPORTED)
        // "https://good.com@bad.com" style addresses are a classic trick.
        if (url.userInfo != null) return Decision.Block(Reason.UNSUPPORTED)
        val host = normalizeHost(url.host) ?: return Decision.Block(Reason.UNSUPPORTED)

        blockedReason(host)?.let { return Decision.Block(it) }
        if (isAiChat(url, host, mainFrame)) return Decision.Block(Reason.AI_CHAT)

        if (scheme == "http") {
            return Decision.Redirect("https" + raw.trim().substring(4))
        }
        if (mainFrame) {
            searchRule(url, host)?.let { return it }
        }
        return Decision.Allow(raw.trim(), host)
    }

    private fun blockedReason(host: String): Reason? {
        val tld = host.substringAfterLast('.')
        return when {
            tld in adultTlds || adultWords.any { host.contains(it) } -> Reason.ADULT
            host.matchesAny(socialHosts) -> Reason.SOCIAL
            host.matchesAny(proxyHosts) -> Reason.PROXY
            host.matchesAny(otherSearchHosts) || "yandex" in host.split('.') -> Reason.SEARCH_ENGINE
            host.matchesAny(aiChatHosts) -> Reason.AI_CHAT
            else -> null
        }
    }

    /** DuckDuckGo's AI chat is not covered by safe search, so it stays off. */
    private fun isAiChat(url: URL, host: String, mainFrame: Boolean): Boolean {
        if (host != SAFE_SEARCH_HOST && host !in duckHosts) return false
        if (url.path.startsWith("/duckchat") || url.path.startsWith("/aichat")) return true
        if (!mainFrame) return false
        val params = params(url)
        return params["ia"] == "chat" || params["iax"] == "chat" || "duckai" in params
    }

    private fun searchRule(url: URL, host: String): Decision? {
        val params = params(url)
        val query = params["q"]
        val strictness = params["kp"]
        val safeOff = query?.contains("!safeoff", ignoreCase = true) == true
        val path = url.path

        fun locked(): Decision {
            val cleaned = cleanQuery(query.orEmpty())
            return Decision.Redirect(if (cleaned.isEmpty()) SAFE_SEARCH_HOME else searchUrl(cleaned))
        }

        if (host == SAFE_SEARCH_HOST) {
            return if ((strictness != null && strictness != "1") || safeOff) locked() else null
        }
        if (host in duckHosts) {
            if (path.startsWith("/l/")) return null
            val isSearchOrHome = query != null || path.isEmpty() || path == "/"
            return if (isSearchOrHome && (strictness != "1" || safeOff)) locked() else null
        }
        // This host serves raw proxied images; fine inside a results page, not on its own.
        if (host == "external-content.duckduckgo.com") return Decision.Block(Reason.UNSUPPORTED)

        if (googleHost.matches(host)) {
            val searchPath = listOf("/search", "/images", "/imghp", "/imgres", "/videohp")
                .any { path.startsWith(it) }
            val homeWithQuery = query != null && (path.isEmpty() || path == "/" || path == "/webhp")
            if (searchPath || homeWithQuery || host.startsWith("images.")) return locked()
        }
        return null
    }

    private fun cleanQuery(query: String): String =
        query.split(Regex("\\s+"))
            .filter { it.isNotEmpty() && !it.contains("!safeoff", ignoreCase = true) }
            .joinToString(" ")

    private fun parse(raw: String): URL? {
        val text = raw.trim()
        if (text.contains('\\')) return null
        return try {
            URL(text)
        } catch (_: MalformedURLException) {
            null
        }
    }

    /** Lower-case ASCII domain name, or null for IP addresses and malformed hosts. */
    private fun normalizeHost(host: String): String? {
        val ascii = try {
            IDN.toASCII(host, IDN.ALLOW_UNASSIGNED)
        } catch (_: IllegalArgumentException) {
            return null
        }.lowercase(Locale.ROOT).trimEnd('.')
        if (!ascii.contains('.') || !hostChars.matches(ascii)) return null
        // A numeric last label means browsers read the host as an IP address.
        if (numericLabel.matches(ascii.substringAfterLast('.'))) return null
        return ascii
    }

    private fun params(url: URL): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        url.query?.split('&')?.forEach { pair ->
            val name = decode(pair.substringBefore('='))
            // The last value wins, so "kp=1&kp=-2" reads as -2 and gets locked again.
            if (name.isNotEmpty()) result[name] = decode(pair.substringAfter('=', ""))
        }
        return result
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: IllegalArgumentException) {
        value
    }

    private fun String.matchesAny(domains: List<String>) =
        domains.any { this == it || endsWith(".$it") }
}
