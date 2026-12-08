package com.ziquetic.zless

import com.ziquetic.zless.filter.DownloadPolicy
import com.ziquetic.zless.filter.FamilyDns
import com.ziquetic.zless.filter.FamilyDns.Verdict
import com.ziquetic.zless.filter.UrlPolicy
import com.ziquetic.zless.filter.UrlPolicy.Decision
import com.ziquetic.zless.filter.UrlPolicy.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterTest {
    private fun page(url: String) = UrlPolicy.evaluate(url, mainFrame = true)
    private fun reason(url: String) = (page(url) as? Decision.Block)?.reason
    private fun redirect(url: String) = (page(url) as? Decision.Redirect)?.url
    private fun allowed(url: String) = page(url) is Decision.Allow

    @Test fun ordinarySitesPassTheLocalRules() {
        listOf(
            "https://www.wikipedia.org/", "https://github.com/ziquetic",
            "https://www.sussex.ac.uk/", "https://www.google.com/",
            "https://classroom.google.com/u/0", "https://www.netflix.com/",
            "https://safe.duckduckgo.com/?q=moon&kp=1", "https://safe.duckduckgo.com/?q=moon"
        ).forEach { assertTrue(it, allowed(it)) }
    }

    @Test fun adultAndRiskyHostsAreBlocked() {
        assertEquals(Reason.ADULT, reason("https://example.xxx/"))
        assertEquals(Reason.ADULT, reason("https://www.some-porn-site.com/"))
        assertEquals(Reason.ADULT, reason("https://SOME-PORN-SITE.COM./"))
        assertEquals(Reason.ADULT, reason("http://best-casino.example.com/"))
        assertEquals(Reason.SOCIAL, reason("https://old.reddit.com/r/all"))
        assertEquals(Reason.SOCIAL, reason("https://x.com/home"))
        assertEquals(Reason.PROXY, reason("https://example-com.translate.goog/"))
        assertEquals(Reason.SEARCH_ENGINE, reason("https://www.bing.com/images/search?q=a"))
        assertEquals(Reason.SEARCH_ENGINE, reason("https://yandex.ru/"))
    }

    @Test fun addressTricksAreRefused() {
        listOf(
            "https://192.168.1.1/", "https://3232235777/", "https://0x7f.0x0.0x0.0x1/",
            "https://[::1]/", "https://localhost/", "https://wikipedia.org@example.com/",
            "https://wikipedia.org\\@example.com/", "https://%65xample.com/",
            "file:///sdcard/a.html", "javascript:alert(1)", "intent://x#Intent;end"
        ).forEach { assertEquals(it, Reason.UNSUPPORTED, reason(it)) }
    }

    @Test fun plainHttpIsUpgraded() {
        assertEquals("https://example.com/a?b=1", redirect("http://example.com/a?b=1"))
    }

    @Test fun otherSearchesAreMovedToLockedSafeSearch() {
        val locked = "https://safe.duckduckgo.com/?q=red+moon&kp=1"
        assertEquals(locked, redirect("https://www.google.com/search?q=red+moon&safe=off"))
        assertEquals(locked, redirect("https://www.google.co.in/search?q=red+moon&tbm=isch"))
        assertEquals(locked, redirect("https://duckduckgo.com/?q=red+moon&kp=-2"))
        assertEquals(locked, redirect("https://html.duckduckgo.com/html/?q=red+moon"))
        assertEquals(locked, redirect("https://safe.duckduckgo.com/?q=red+moon&kp=-2"))
        assertEquals(locked, redirect("https://safe.duckduckgo.com/?q=red+moon&kp=1&kp=-2"))
        assertEquals(locked, redirect("https://safe.duckduckgo.com/?q=%21safeoff+red+moon"))
        assertEquals(UrlPolicy.SAFE_SEARCH_HOME, redirect("https://duckduckgo.com/"))
        assertEquals(UrlPolicy.SAFE_SEARCH_HOME, redirect("https://images.google.com/"))
    }

    @Test fun redirectTargetsDoNotRedirectAgain() {
        assertTrue(allowed(UrlPolicy.SAFE_SEARCH_HOME))
        assertTrue(allowed(UrlPolicy.searchUrl("a & b = c")))
        assertTrue(allowed("https://duckduckgo.com/?q=moon&kp=1"))
    }

    @Test fun searchRulesDoNotBreakSubresources() {
        val url = "https://www.google.com/images/branding/logo.png"
        assertTrue(UrlPolicy.evaluate(url, mainFrame = false) is Decision.Allow)
        assertTrue(UrlPolicy.evaluate("https://duckduckgo.com/y.js?q=a", false) is Decision.Allow)
        assertTrue(UrlPolicy.evaluate("https://cdn.example.xxx/a.jpg", false) is Decision.Block)
    }

    @Test fun typedTextBecomesAnAddressOrASearch() {
        assertEquals("https://wikipedia.org", UrlPolicy.fromInput(" wikipedia.org ")!!.url)
        assertNull(UrlPolicy.fromInput("wikipedia.org")!!.query)
        assertEquals("what is 3.14", UrlPolicy.fromInput("what is 3.14")!!.query)
        assertEquals("3.14", UrlPolicy.fromInput("3.14")!!.query)
        assertEquals("moon", UrlPolicy.fromInput("!safeoff moon")!!.query)
        assertNull(UrlPolicy.fromInput("   "))
        assertEquals("a & b", UrlPolicy.searchQueryOf(UrlPolicy.searchUrl("a & b")))
    }

    @Test fun aiChatIsOff() {
        assertEquals(Reason.AI_CHAT, reason("https://duck.ai/"))
        assertEquals(Reason.AI_CHAT, reason("https://safe.duckduckgo.com/?q=hi&ia=chat"))
        assertEquals(Reason.AI_CHAT, reason("https://duckduckgo.com/?q=hi&duckai=1"))
        val api = "https://duckduckgo.com/duckchat/v1/chat"
        assertTrue(UrlPolicy.evaluate(api, mainFrame = false) is Decision.Block)
    }

    @Test fun onlyResultPagesCountAsSearches() {
        assertEquals("ff", UrlPolicy.searchQueryOf("https://safe.duckduckgo.com/?q=ff&ia=web"))
        assertNull(UrlPolicy.searchQueryOf("https://safe.duckduckgo.com/help?q=ff"))
        assertNull(UrlPolicy.searchQueryOf("https://example.com/?q=ff"))
    }

    // -------------------------------------------------------------- downloads

    private fun file(url: String, disposition: String? = null, type: String? = null) =
        DownloadPolicy.choose(url, disposition, type)

    @Test fun safeFilesCanBeDownloaded() {
        assertEquals("notes.pdf", file("https://example.com/a/notes.pdf?x=1")!!.name)
        assertEquals("application/pdf", file("https://example.com/notes.PDF")!!.mimeType)
        assertEquals("my photo.jpg",
            file("https://example.com/get", "attachment; filename=\"my photo.jpg\"")!!.name)
        assertEquals("पाठ 1.pdf", file("https://example.com/get",
            "attachment; filename*=UTF-8''%E0%A4%AA%E0%A4%BE%E0%A4%A0%201.pdf")!!.name)
        assertEquals("get.php.pdf", file("https://example.com/get.php", type = "application/pdf")!!.name)
    }

    @Test fun appsAndUnknownFilesAreRefused() {
        assertNull(file("https://example.com/game.apk"))
        assertNull(file("https://example.com/game.apk", type = "image/png"))
        assertNull(file("https://example.com/a.pdf", type = "application/vnd.android.package-archive"))
        assertNull(file("https://example.com/get", "attachment; filename=setup.exe"))
        assertNull(file("https://example.com/page.html", type = "text/html"))
        assertNull(file("https://example.com/blob", type = "application/octet-stream"))
    }

    @Test fun fileNamesCannotEscapeTheFolder() {
        val name = file("https://example.com/get", "attachment; filename=\"../../x\u202Efdp.png\"")!!.name
        assertEquals("xfdp.png", name)
    }

    // -------------------------------------------------------------- family DNS

    /** A DNS reply for [host] with one A record holding [ip]. */
    private fun reply(host: String, ip: List<Int>, rcode: Int = 0): ByteArray {
        val query = FamilyDns.buildQuery(host)!!
        query[2] = 0x81.toByte()
        query[3] = (0x80 or rcode).toByte()
        query[7] = 1
        val record = listOf(0xC0, 0x0C, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4) + ip
        return query + record.map { it.toByte() }.toByteArray()
    }

    @Test fun zeroAddressMeansBlocked() {
        assertEquals(Verdict.BLOCKED, FamilyDns.parse(reply("bad.example", listOf(0, 0, 0, 0))))
        assertEquals(Verdict.ALLOWED, FamilyDns.parse(reply("good.example", listOf(93, 184, 0, 1))))
    }

    @Test fun brokenRepliesAreNeverTreatedAsSafe() {
        val good = reply("good.example", listOf(1, 2, 3, 4))
        assertEquals(Verdict.UNKNOWN, FamilyDns.parse(ByteArray(0)))
        assertEquals(Verdict.UNKNOWN, FamilyDns.parse(good.copyOf(good.size - 2)))
        assertEquals(Verdict.UNKNOWN, FamilyDns.parse(reply("a.example", listOf(1, 2, 3, 4), rcode = 2)))
    }

    @Test fun answersAreCachedButFailuresAreNot() {
        var calls = 0
        var online = false
        val dns = FamilyDns(transport = {
            calls++
            if (online) reply("good.example", listOf(1, 2, 3, 4)) else null
        })
        assertEquals(Verdict.UNKNOWN, dns.check("good.example"))
        assertNull(dns.cached("good.example"))
        online = true
        assertEquals(Verdict.ALLOWED, dns.check("good.example"))
        val before = calls
        assertEquals(Verdict.ALLOWED, dns.check("good.example"))
        assertEquals(before, calls)
    }

    // -------------------------------------------------------------- passwords

    @Test fun passwordHashMatchesOnlyTheSamePassword() {
        val salt = PasswordHash.newSalt()
        val hash = PasswordHash.hash("correct horse", salt)
        assertTrue(PasswordHash.matches("correct horse", salt, hash))
        assertFalse(PasswordHash.matches("Correct horse", salt, hash))
        assertTrue(salt.contentEquals(PasswordHash.fromHex(PasswordHash.toHex(salt))))
    }
}
