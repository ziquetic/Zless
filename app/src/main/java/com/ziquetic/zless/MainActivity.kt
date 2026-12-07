package com.ziquetic.zless

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.webkit.SafeBrowsingResponse
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.URLEncoder
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var browser: WebView
    private lateinit var address: EditText
    private lateinit var status: TextView

    // Temporary development hook. Production strict filtering requires a maintained
    // age-inappropriate-domain classification service; this empty set is NOT protection.
    private val blockedHosts = emptySet<String>()

    private val screenBackground = Color.BLACK
    private val panel = Color.rgb(25, 25, 25)
    private val accent = Color.WHITE
    private val primaryText = Color.WHITE
    private val secondaryText = Color.rgb(160, 160, 160)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildBrowser()
        val incoming = intent?.data?.toString()
        if (!incoming.isNullOrBlank()) navigate(incoming) else showHome()
    }

    private fun buildBrowser() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(screenBackground)
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        val brand = TextView(this).apply {
            text = "zless"
            textSize = 27f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = -0.04f
            setTextColor(primaryText)
        }
        header.addView(brand, LinearLayout.LayoutParams(0, dp(44), 1f))
        val protection = TextView(this).apply {
            text = "●  SAFE MODE"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(Color.rgb(190, 165, 255))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(panel)
        }
        header.addView(protection)
        root.addView(header)

        address = EditText(this).apply {
            hint = "Search or enter website"
            textSize = 14f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            setTextColor(primaryText)
            setHintTextColor(secondaryText)
            setPadding(dp(14), 0, dp(12), 0)
            setBackgroundColor(panel)
        }
        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(8))
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(50), 1f))
        val go = actionButton("Go") { navigateFromAddress() }
        addressRow.addView(go, LinearLayout.LayoutParams(dp(62), dp(50)).apply {
            leftMargin = dp(8)
        })
        root.addView(addressRow)

        status = TextView(this).apply {
            text = "Web threat protection: WebView Safe Browsing"
            textSize = 11f
            setTextColor(Color.rgb(190, 165, 255))
            setPadding(dp(2), dp(4), dp(2), dp(10))
        }
        root.addView(status)

        browser = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = false
            settings.domStorageEnabled = false
            settings.safeBrowsingEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            webViewClient = ZlessWebViewClient()
        }
        root.addView(browser, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        bottom.addView(actionButton("‹") { if (browser.canGoBack()) browser.goBack() }, equalButton())
        bottom.addView(actionButton("Home") { showHome() }, equalButton())
        bottom.addView(actionButton("↻") { browser.reload() }, equalButton())
        bottom.addView(actionButton("›") { if (browser.canGoForward()) browser.goForward() }, equalButton())
        root.addView(bottom)

        setContentView(root)
        address.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                navigateFromAddress()
                true
            } else false
        }
    }

    private fun equalButton() = LinearLayout.LayoutParams(0, dp(46), 1f).apply {
        setMargins(dp(3), 0, dp(3), 0)
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setTextColor(Color.BLACK)
        setBackgroundColor(accent)
        setOnClickListener { action() }
    }

    private fun navigateFromAddress() {
        val input = address.text.toString().trim()
        if (input.isEmpty()) return
        val isExplicitUrl = input.startsWith("https://", true) ||
            input.startsWith("http://", true)
        val looksLikeDomain = input.contains(".") && !input.contains(" ")
        val target = when {
            isExplicitUrl -> input
            looksLikeDomain -> "https://$input"
            else -> "https://html.duckduckgo.com/html/?q=" +
                URLEncoder.encode(input, "UTF-8") + "&kp=1"
        }
        navigate(target)
    }

    private fun navigate(raw: String) {
        val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull()
        val scheme = uri?.scheme?.lowercase(Locale.ROOT)
        val host = uri?.host?.lowercase(Locale.ROOT)
        if ((scheme != "https" && scheme != "http") || host.isNullOrBlank()) {
            showBlocked("Only valid HTTP or HTTPS website addresses are supported.")
            return
        }
        if (isBlocked(host)) {
            showBlocked("This address is blocked by the current Zless rules.")
            return
        }
        address.setText(uri.toString())
        browser.loadUrl(uri.toString())
    }

    private fun isBlocked(host: String): Boolean =
        blockedHosts.any { item -> host == item || host.endsWith(".$item") }

    private fun showHome() {
        address.setText("")
        status.text = "ZLESS PROTECTION  •  WEBVIEW SAFE BROWSING"
        browser.loadDataWithBaseURL(
            "https://zless.home/",
            """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>
            *{box-sizing:border-box}
            body{margin:0;background:#000;color:#fff;font-family:Arial,sans-serif}
            main{max-width:720px;margin:0 auto;padding:22px 18px 40px}
            .top{display:flex;align-items:center;gap:11px;margin:4px 0 36px}
            .mark{width:38px;height:38px;border:2px solid #fff;border-radius:12px;display:grid;
            place-items:center;font-size:22px;font-weight:800}
            .brand{font-size:20px;font-weight:700;letter-spacing:1.8px}
            .topright{margin-left:auto;color:#ddd;font-size:13px;border:1px solid #555;
            border-radius:20px;padding:8px 12px}
            .welcome{font-size:13px;color:#aaa;margin:0 0 8px}
            h1{font-size:27px;line-height:1.2;margin:0 0 24px;font-weight:600}
            .search{height:54px;border:1px solid #555;border-radius:30px;background:#171717;
            display:flex;align-items:center;padding:0 17px;gap:12px;margin-bottom:30px}
            .search .glass{font-size:22px;color:#fff}
            .search input{min-width:0;flex:1;background:transparent;border:0;outline:0;color:#fff;
            font-size:15px}
            .search input::placeholder{color:#aaa}
            .search button{background:#fff;color:#000;border:0;border-radius:20px;padding:8px 14px;font-weight:600}
            .section{display:flex;align-items:center;justify-content:space-between;margin:0 0 15px}
            h2{font-size:16px;font-weight:600;margin:0}
            .subtle{font-size:11px;color:#999}
            .grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:12px;margin-bottom:34px}
            .tile{color:#fff;text-decoration:none;text-align:center;min-width:0}
            .bubble{width:54px;height:54px;margin:0 auto 9px;border-radius:50%;background:#1d1d1d;
            border:1px solid #444;display:grid;place-items:center;font-size:20px;font-weight:600}
            .tile span{display:block;font-size:11px;color:#ddd;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
            .card{background:#141414;border:1px solid #333;border-radius:17px;padding:17px;margin-bottom:13px}
            .cardtop{font-size:10px;letter-spacing:1.4px;color:#aaa;margin-bottom:9px;text-transform:uppercase}
            .card h3{font-size:16px;margin:0 0 8px;font-weight:600}
            .card p{font-size:12px;line-height:1.55;color:#bbb;margin:0}
            .discover{margin-top:2px}
            .foot{text-align:center;color:#777;font-size:10px;margin-top:26px;letter-spacing:1px}
            @media(max-width:360px){main{padding:18px 13px}.grid{gap:7px}.bubble{width:48px;height:48px}}
            </style></head><body><main>
            <header class="top"><div class="mark">Z</div><div class="brand">ZLESS</div>
            <div class="topright">● Safe mode</div></header>
            <p class="welcome">Welcome to Zless</p>
            <h1>What would you like<br>to explore?</h1>
            <form class="search" action="https://html.duckduckgo.com/html/" method="get">
              <span class="glass">⌕</span>
              <input name="q" type="search" placeholder="Search the web or enter a URL" autocomplete="off">
              <input type="hidden" name="kp" value="1">
              <button type="submit">Go</button>
            </form>
            <div class="section"><h2>Shortcuts</h2><span class="subtle">Quick access</span></div>
            <div class="grid">
              <a class="tile" href="https://www.wikipedia.org/"><div class="bubble">W</div><span>Wikipedia</span></a>
              <a class="tile" href="https://www.khanacademy.org/"><div class="bubble">K</div><span>Khan Academy</span></a>
              <a class="tile" href="https://github.com/"><div class="bubble">⌘</div><span>GitHub</span></a>
              <a class="tile" href="https://www.mozilla.org/"><div class="bubble">M</div><span>Mozilla</span></a>
            </div>
            <div class="section discover"><h2>Discover</h2><span class="subtle">From Zless</span></div>
            <div class="card"><div class="cardtop">Browse smarter</div><h3>Pause before you open a link</h3>
              <p>Check the address carefully and avoid entering personal information on unfamiliar websites.</p></div>
            <div class="card"><div class="cardtop">Protection</div><h3>Web threat checks are enabled</h3>
              <p>WebView Safe Browsing helps warn about some known dangerous pages. Age-based content filtering is still being developed.</p></div>
            <div class="foot">ZLESS · SIMPLE WEB BROWSING</div>
            </main></body></html>
            """.trimIndent(),
            "text/html", "UTF-8", null
        )
    }

    private fun showBlocked(message: String) {
        status.text = "Navigation stopped"
        browser.loadDataWithBaseURL(
            null,
            """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{background:#0a0a11;color:#f7f7fc;font-family:Arial;text-align:center;padding:48px 22px}
            h2{color:#bda5ff}p{color:#aaaabd;line-height:1.6}</style></head>
            <body><h2>Can't open this page</h2><p>$message</p><p>Return to Zless home to continue.</p></body></html>
            """.trimIndent(),
            "text/html", "UTF-8", null
        )
    }

    private inner class ZlessWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            val uri = request?.url ?: return true
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val host = uri.host?.lowercase(Locale.ROOT) ?: return true
            if (scheme != "https" && scheme != "http") return true
            if (isBlocked(host)) {
                showBlocked("This address is listed in the current block rules.")
                return true
            }
            address.setText(uri.toString())
            return false
        }

        override fun onSafeBrowsingHit(
            view: WebView?,
            request: WebResourceRequest?,
            threatType: Int,
            callback: SafeBrowsingResponse
        ) {
            callback.backToSafety(true)
            status.text = "Unsafe page stopped by WebView Safe Browsing"
            Toast.makeText(this@MainActivity, "Zless stopped an unsafe page", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::browser.isInitialized && browser.canGoBack()) browser.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::browser.isInitialized) {
            browser.stopLoading()
            browser.destroy()
        }
        super.onDestroy()
    }
}
