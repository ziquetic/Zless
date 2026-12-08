package com.ziquetic.zless

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.ziquetic.zless.filter.DownloadPolicy
import com.ziquetic.zless.filter.FamilyDns
import com.ziquetic.zless.filter.FamilyDns.Verdict
import com.ziquetic.zless.filter.UrlPolicy
import com.ziquetic.zless.filter.UrlPolicy.Decision
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class Tab {
    var web: WebView? = null
    var icon: Bitmap? = null
    /** Small picture for the tab switcher. Kept in memory only. */
    var thumbnail: Bitmap? = null
    /** null means the Zless home screen. */
    var url: String? = null
    var title = ""
    /** Message to show instead of the page, or null. */
    var blocked: String? = null
    var blockedKeepsPage = false
    /** Bumped on every navigation so a slow safety check cannot load a stale page. */
    var request = 0
}

/** Every way a page can load goes through the filter in this class. */
class Browser(
    private val activity: Activity,
    private val history: HistoryStore,
    private val downloads: Downloads,
    private val listener: Listener
) {
    interface Listener {
        fun onTabChanged(tab: Tab)
        fun onProgress(tab: Tab, percent: Int)
        fun onFullscreen(view: View?, callback: WebChromeClient.CustomViewCallback?)
    }

    private val dns = FamilyDns()
    private val io = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())

    init {
        // Requests made by service workers skip WebViewClient, so filter them here too.
        ServiceWorkerController.getInstance().setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? =
                if (isResourceAllowed(request.url.toString())) null else emptyResponse()
        })
        restrictYouTube()
    }

    fun open(tab: Tab, address: String) {
        val ticket = ++tab.request
        when (val decision = UrlPolicy.evaluate(address, mainFrame = true)) {
            is Decision.Block -> block(tab, message(decision.reason), keepsPage = true)
            is Decision.Redirect -> open(tab, decision.url)
            is Decision.Allow -> {
                tab.blocked = null
                tab.url = decision.url
                val known = dns.cached(decision.host)
                if (known != null) {
                    finishCheck(tab, decision.url, known)
                    return
                }
                listener.onTabChanged(tab)
                listener.onProgress(tab, 10)
                io.execute {
                    val verdict = dns.check(decision.host)
                    main.post { if (ticket == tab.request) finishCheck(tab, decision.url, verdict) }
                }
            }
        }
    }

    fun goHome(tab: Tab) {
        destroy(tab)
        tab.url = null
        tab.title = ""
        tab.icon = null
        tab.thumbnail = null
        tab.blocked = null
        listener.onTabChanged(tab)
    }

    fun dismissBlock(tab: Tab) {
        val shown = tab.web?.url
        if (tab.blockedKeepsPage && shown != null && shown.startsWith("https://")) {
            tab.blocked = null
            tab.url = shown
            listener.onTabChanged(tab)
        } else {
            goHome(tab)
        }
    }

    fun destroy(tab: Tab) {
        tab.request++
        tab.web?.let { web ->
            tab.web = null
            (web.parent as? android.view.ViewGroup)?.removeView(web)
            web.stopLoading()
            web.destroy()
        }
    }

    fun shutdown() {
        io.shutdownNow()
        main.removeCallbacksAndMessages(null)
    }

    private fun finishCheck(tab: Tab, url: String, verdict: Verdict) {
        when (verdict) {
            Verdict.ALLOWED -> {
                if (isYouTube(url)) restrictYouTube()
                val web = tab.web ?: createWeb(tab).also { tab.web = it }
                listener.onTabChanged(tab)
                web.loadUrl(url)
            }
            Verdict.BLOCKED -> block(tab, ADULT_OR_HARMFUL, keepsPage = true)
            Verdict.UNKNOWN -> block(tab, CHECK_FAILED, keepsPage = true)
        }
    }

    private fun block(tab: Tab, message: String, keepsPage: Boolean) {
        tab.request++
        tab.blocked = message
        tab.blockedKeepsPage = keepsPage
        tab.web?.stopLoading()
        // Unload anything that already started to show.
        if (!keepsPage) tab.web?.loadUrl("about:blank")
        listener.onProgress(tab, 100)
        listener.onTabChanged(tab)
    }

    private fun recheck(view: WebView, host: String) {
        io.execute {
            val verdict = dns.check(host)
            if (verdict == Verdict.ALLOWED) return@execute
            main.post {
                val tab = view.tag as? Tab ?: return@post
                if (tab.web !== view || view.url?.contains(host, ignoreCase = true) != true) return@post
                val message = if (verdict == Verdict.BLOCKED) ADULT_OR_HARMFUL else CHECK_FAILED
                block(tab, message, keepsPage = false)
            }
        }
    }

    /** Blocking: only call from WebView's background threads. */
    private fun isResourceAllowed(url: String): Boolean {
        val scheme = url.substringBefore(':').lowercase(Locale.ROOT)
        if (scheme != "https" && scheme != "http") return true
        return when (val decision = UrlPolicy.evaluate(url, mainFrame = false)) {
            is Decision.Block -> false
            // Plain http is refused by the platform (usesCleartextTraffic=false).
            is Decision.Redirect -> true
            is Decision.Allow -> dns.check(decision.host) == Verdict.ALLOWED
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWeb(tab: Tab) = WebView(activity).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.safeBrowsingEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setGeolocationEnabled(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(false)
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        setDownloadListener { url, userAgent, disposition, mimeType, _ ->
            download(tab, url, userAgent, disposition, mimeType)
        }
        tag = tab
        webViewClient = Client(tab)
        webChromeClient = Chrome(tab)
    }

    private fun download(tab: Tab, url: String, userAgent: String?, disposition: String?, type: String?) {
        // Opening a file does not change the page, so put the address bar back.
        main.post {
            val shown = tab.web?.url
            listener.onProgress(tab, 100)
            if (shown == null || shown == url || !shown.startsWith("https://")) {
                goHome(tab)
            } else {
                tab.url = shown
                listener.onTabChanged(tab)
            }
        }
        if (!url.startsWith("http", ignoreCase = true)) {
            toast("This kind of download is not supported")
            return
        }
        io.execute {
            val result = try {
                startDownload(url, userAgent, disposition, type)
            } catch (_: IOException) {
                "Download failed"
            } catch (_: RuntimeException) {
                "Download failed"
            }
            main.post { toast(result) }
        }
    }

    /**
     * Follows redirects one at a time so every address is checked before anything is saved.
     * Runs in the background and returns the message to show.
     */
    private fun startDownload(url: String, userAgent: String?, disposition: String?, type: String?): String {
        var current = url
        repeat(8) {
            when (val decision = UrlPolicy.evaluate(current, mainFrame = false)) {
                is Decision.Block -> return "Download blocked for safety"
                is Decision.Redirect -> {
                    current = decision.url
                }
                is Decision.Allow -> {
                    if (dns.check(decision.host) != Verdict.ALLOWED) return "Download blocked for safety"
                    val cookie = CookieManager.getInstance().getCookie(current)
                    val connection = URL(current).openConnection() as HttpURLConnection
                    try {
                        connection.instanceFollowRedirects = false
                        connection.connectTimeout = 8000
                        connection.readTimeout = 8000
                        userAgent?.let { connection.setRequestProperty("User-Agent", it) }
                        cookie?.let { connection.setRequestProperty("Cookie", it) }
                        val code = connection.responseCode
                        if (code in 300..399) {
                            val next = connection.getHeaderField("Location") ?: return "Download failed"
                            current = URL(URL(current), next).toString()
                        } else {
                            if (code !in 200..299) return "Download failed"
                            val file = DownloadPolicy.choose(
                                current,
                                connection.getHeaderField("Content-Disposition") ?: disposition,
                                connection.contentType ?: type
                            ) ?: return "This file type is not allowed in Zless"
                            downloads.enqueue(current, file, userAgent, cookie)
                            return "Downloading ${file.name}"
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
            }
        }
        return "Download failed"
    }

    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }

    private inner class Client(private val tab: Tab) : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val scheme = request.url.scheme?.lowercase(Locale.ROOT)
            if (scheme != "https" && scheme != "http") {
                // intent:, market:, tel: and friends would leave the safe browser.
                return request.isForMainFrame || scheme !in setOf("about", "data", "blob")
            }
            val url = request.url.toString()
            // Redirects inside frames are not seen by shouldInterceptRequest.
            if (!request.isForMainFrame) {
                val frame = UrlPolicy.evaluate(url, mainFrame = false)
                return frame is Decision.Block ||
                    (frame is Decision.Allow && dns.cached(frame.host) == Verdict.BLOCKED)
            }
            val decision = UrlPolicy.evaluate(url, mainFrame = true)
            if (decision is Decision.Allow && dns.cached(decision.host) == Verdict.ALLOWED) {
                tab.request++
                tab.url = url
                return false
            }
            open(tab, url)
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url.toString()
            if (!request.isForMainFrame) {
                return if (isResourceAllowed(url)) null else emptyResponse()
            }
            // Second line of defence: form posts never reach shouldOverrideUrlLoading.
            val stop: () -> Unit = when (val decision = UrlPolicy.evaluate(url, mainFrame = true)) {
                is Decision.Block -> ({ block(tab, message(decision.reason), keepsPage = false) })
                is Decision.Redirect -> ({ open(tab, decision.url) })
                is Decision.Allow -> when (dns.check(decision.host)) {
                    Verdict.ALLOWED -> return null
                    Verdict.BLOCKED -> ({ block(tab, ADULT_OR_HARMFUL, keepsPage = false) })
                    Verdict.UNKNOWN -> ({ block(tab, CHECK_FAILED, keepsPage = false) })
                }
            }
            main.post { if (tab.web === view) stop() }
            return emptyResponse()
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (url.startsWith("http")) tab.icon = favicon
        }

        // Also fires when a page changes its address with JavaScript.
        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (tab.web !== view || tab.blocked != null || !url.startsWith("http")) return
            when (val decision = UrlPolicy.evaluate(url, mainFrame = true)) {
                is Decision.Block -> block(tab, message(decision.reason), keepsPage = false)
                is Decision.Redirect -> open(tab, decision.url)
                is Decision.Allow -> {
                    val known = dns.cached(decision.host)
                    if (known == Verdict.BLOCKED) return
                    // Some redirects (after a form post) arrive here without an earlier check.
                    if (known == null) recheck(view, decision.host)
                    tab.url = url
                    if (isYouTube(url)) restrictYouTube()
                    history.addPage(url, decision.host)
                    UrlPolicy.searchQueryOf(url)?.let { history.addSearch(it) }
                    listener.onTabChanged(tab)
                }
            }
        }

        override fun onSafeBrowsingHit(
            view: WebView,
            request: WebResourceRequest,
            threatType: Int,
            callback: SafeBrowsingResponse
        ) {
            callback.backToSafety(false)
            toast("Zless stopped an unsafe page")
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (tab.web === view) goHome(tab)
            return true
        }
    }

    private inner class Chrome(private val tab: Tab) : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            listener.onProgress(tab, newProgress)
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            val url = view.url ?: return
            if (title.isNullOrBlank() || tab.blocked != null || !url.startsWith("http")) return
            tab.title = title
            history.updateTitle(url, title)
        }

        override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
            tab.icon = icon
        }

        override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
            listener.onFullscreen(view, callback)
        }

        override fun onHideCustomView() {
            listener.onFullscreen(null, null)
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            request.deny()
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: GeolocationPermissions.Callback
        ) {
            callback.invoke(origin, false, false)
        }
    }

    private fun emptyResponse() = WebResourceResponse(
        "text/plain", "utf-8", 403, "Blocked", emptyMap<String, String>(),
        ByteArrayInputStream(ByteArray(0))
    )

    private fun isYouTube(url: String) =
        url.contains("youtube", ignoreCase = true) || url.contains("youtu.be", ignoreCase = true)

    /** Turns on YouTube Restricted Mode through its preference cookie (best effort). */
    private fun restrictYouTube() {
        val cookies = CookieManager.getInstance()
        for (domain in listOf("youtube.com", "youtube-nocookie.com")) {
            cookies.setCookie(
                "https://$domain",
                "PREF=f2=8000000; Domain=.$domain; Path=/; Secure; Max-Age=31536000"
            )
        }
    }

    private fun message(reason: UrlPolicy.Reason) = when (reason) {
        UrlPolicy.Reason.ADULT -> "This website is for adults (18+), so Zless will not open it."
        UrlPolicy.Reason.SOCIAL -> "This platform can show 18+ content, so it is blocked in Zless."
        UrlPolicy.Reason.PROXY -> "This service can get around the safety filter, so it is blocked."
        UrlPolicy.Reason.SEARCH_ENGINE -> "Only Zless safe search is allowed. Type your search in the bar."
        UrlPolicy.Reason.AI_CHAT -> "AI chat is turned off in Zless."
        UrlPolicy.Reason.UNSUPPORTED -> "This type of address is not supported."
    }

    private companion object {
        const val ADULT_OR_HARMFUL = "This website is marked as adult or harmful, so Zless will not open it."
        const val CHECK_FAILED = "Zless could not run the safety check. Check your internet and try again."
    }
}
