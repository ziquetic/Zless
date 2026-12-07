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

    private val screenBackground = Color.rgb(10, 10, 17)
    private val panel = Color.rgb(25, 25, 37)
    private val accent = Color.rgb(137, 91, 255)
    private val primaryText = Color.rgb(247, 247, 252)
    private val secondaryText = Color.rgb(166, 166, 184)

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
            setBackgroundColor(Color.WHITE)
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
        setTextColor(primaryText)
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
            body{margin:0;background:#0a0a11;color:#f7f7fc;font-family:Arial,sans-serif}
            main{max-width:680px;margin:0 auto;padding:26px 20px 36px}
            .top{display:flex;align-items:center;gap:12px;margin:8px 0 34px}
            .logo{width:42px;height:42px;border-radius:14px;background:linear-gradient(145deg,#9a70ff,#6335d8);
            display:grid;place-items:center;color:white;font-size:25px;font-weight:800;box-shadow:0 8px 24px #7044df55}
            .brand{font-size:21px;font-weight:700;letter-spacing:1.5px}
            .tag{margin-left:auto;font-size:10px;letter-spacing:1px;color:#bca7ff;background:#211a34;
            border:1px solid #39295d;border-radius:20px;padding:9px 11px}
            .eyebrow{font-size:11px;letter-spacing:2px;color:#a98cff;text-transform:uppercase;margin:0 0 10px}
            h1{font-size:29px;line-height:1.18;margin:0 0 10px;letter-spacing:-.6px}
            .sub{font-size:14px;line-height:1.6;color:#aaaabd;margin:0 0 28px}
            .searchhint{padding:15px 16px;border-radius:17px;background:#191925;border:1px solid #302b43;
            color:#aaaabd;font-size:14px;margin-bottom:30px}
            .section{display:flex;align-items:center;justify-content:space-between;margin:0 0 14px}
            h2{font-size:15px;margin:0;font-weight:700}
            .muted{font-size:11px;color:#88889d}
            .grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:10px;margin-bottom:30px}
            .tile{min-width:0;text-decoration:none;color:#e9e7f3;background:#171722;border:1px solid #29283a;
            border-radius:16px;padding:14px 5px;text-align:center}
            .glyph{width:38px;height:38px;margin:0 auto 9px;border-radius:13px;background:#29213d;
            display:grid;place-items:center;color:#c7b4ff;font-size:18px;font-weight:700}
            .tile span{display:block;font-size:11px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
            .feature{padding:18px;border:1px solid #302747;border-radius:18px;
            background:linear-gradient(135deg,#201832,#151521 72%);margin-bottom:13px}
            .feature .eyebrow{margin-bottom:8px}
            .feature h2{font-size:17px;margin-bottom:7px}
            .feature p{font-size:12px;line-height:1.55;color:#aaaabd;margin:0}
            .foot{font-size:10px;color:#77778d;text-align:center;margin-top:26px;line-height:1.6}
            @media(max-width:360px){main{padding:20px 14px}.grid{gap:7px}.tile{padding:12px 3px}}
            </style></head><body><main>
            <header class="top"><div class="logo">Z</div><div class="brand">ZLESS</div>
            <div class="tag">SAFE BY DESIGN</div></header>
            <p class="eyebrow">A better place to browse</p>
            <h1>Your web.<br>With more peace of mind.</h1>
            <p class="sub">Search, learn and explore from one simple space.</p>
            <div class="searchhint">⌕ &nbsp; Use the search or website bar above to get started</div>
            <div class="section"><h2>Quick access</h2><span class="muted">Your shortcuts</span></div>
            <div class="grid">
            <a class="tile" href="https://www.wikipedia.org/"><div class="glyph">W</div><span>Wikipedia</span></a>
            <a class="tile" href="https://www.khanacademy.org/"><div class="glyph">K</div><span>Khan Academy</span></a>
            <a class="tile" href="https://github.com/"><div class="glyph">⌘</div><span>GitHub</span></a>
            <a class="tile" href="https://www.mozilla.org/"><div class="glyph">M</div><span>Mozilla</span></a>
            </div>
            <div class="section"><h2>Explore with care</h2><span class="muted">Zless tips</span></div>
            <div class="feature"><p class="eyebrow">Stay aware</p><h2>Think before you tap</h2>
            <p>Check website addresses carefully. Avoid sharing personal details on sites you do not trust.</p></div>
            <div class="feature"><p class="eyebrow">Protection status</p><h2>Web threat checks are on</h2>
            <p>WebView Safe Browsing can warn about some known dangerous pages. Age-based content filtering is still under development.</p></div>
            <div class="foot">ZLESS • SIMPLE. FOCUSED. YOURS.</div>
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
