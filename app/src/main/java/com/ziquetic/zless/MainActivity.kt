package com.ziquetic.zless

import android.app.Activity
import android.graphics.Color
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
    private lateinit var webView: WebView
    private lateinit var addressBar: EditText
    private lateinit var statusText: TextView

    // Starter hook only; this is NOT a complete adult-content database.
    private val blockedHosts = setOf("example-adult-domain.invalid")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(9, 9, 16))
            setPadding(12, 12, 12, 8)
        }

        val brand = TextView(this).apply {
            text = "ZLESS"
            textSize = 24f
            letterSpacing = 0.22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(8, 12, 8, 12)
        }
        root.addView(brand)

        val addressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        addressBar = EditText(this).apply {
            hint = "Search safely or enter a website"
            textSize = 14f
            singleLine = true
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setBackgroundColor(Color.rgb(29, 29, 42))
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(14, 10, 14, 10)
        }
        addressRow.addView(addressBar, LinearLayout.LayoutParams(0, 48, 1f))
        val goButton = makeButton("Go")
        addressRow.addView(goButton)
        root.addView(addressRow)

        statusText = TextView(this).apply {
            text = "Protection enabled · Safe Browsing on"
            textSize = 11f
            setTextColor(Color.rgb(177, 145, 255))
            setPadding(4, 8, 4, 8)
        }
        root.addView(statusText)

        webView = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = false
            settings.domStorageEnabled = true
            settings.safeBrowsingEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            webViewClient = SafeWebViewClient()
        }
        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(makeButton("Back") { if (webView.canGoBack()) webView.goBack() })
        controls.addView(makeButton("Home") { showHome() })
        controls.addView(makeButton("Forward") { if (webView.canGoForward()) webView.goForward() })
        root.addView(controls)

        setContentView(root)
        goButton.setOnClickListener { navigateFromAddressBar() }
        addressBar.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                navigateFromAddressBar()
                true
            } else false
        }

        val incoming = intent?.data?.toString()
        if (!incoming.isNullOrBlank()) openUrl(incoming) else showHome()
    }

    private fun makeButton(label: String, action: (() -> Unit)? = null): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(105, 65, 210))
            setOnClickListener { action?.invoke() }
        }
    }

    private fun navigateFromAddressBar() {
        val input = addressBar.text.toString().trim()
        if (input.isEmpty()) return
        val looksLikeUrl = input.contains(".") && !input.contains(" ") &&
            !input.startsWith("http", ignoreCase = true)
        val target = when {
            input.startsWith("https://", true) || input.startsWith("http://", true) -> input
            looksLikeUrl -> "https://$input"
            else -> "https://www.google.com/search?q=" +
                URLEncoder.encode(input, "UTF-8") + "&safe=active"
        }
        openUrl(target)
    }

    private fun openUrl(rawUrl: String) {
        val normalized = rawUrl.trim()
        if (!normalized.startsWith("https://", true) &&
            !normalized.startsWith("http://", true)) {
            showBlockedPage("Only secure web links are supported.")
            return
        }
        val host = runCatching {
            android.net.Uri.parse(normalized).host?.lowercase(Locale.ROOT)
        }.getOrNull()
        if (host.isNullOrBlank() || isBlockedHost(host)) {
            showBlockedPage("This website is blocked by Zless protection.")
            return
        }
        addressBar.setText(normalized)
        webView.loadUrl(normalized)
    }

    private fun isBlockedHost(host: String): Boolean =
        blockedHosts.any { blocked -> host == blocked || host.endsWith(".$blocked") }

    private fun showHome() {
        addressBar.setText("")
        webView.loadDataWithBaseURL(
            "https://zless.local/",
            """
            <!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
            body{margin:0;background:#090910;color:#f7f7fc;font-family:Arial,sans-serif;
            display:flex;min-height:100vh;align-items:center;justify-content:center;text-align:center}
            main{padding:28px}h1{letter-spacing:8px;font-size:32px}
            p{color:#aaaabd;line-height:1.6}.shield{font-size:38px;color:#a98aff}
            </style></head><body><main><div class="shield">◆</div><h1>ZLESS</h1>
            <p>Browse freely. Browse safely.</p><p>Safe Browsing is enabled.</p></main></body></html>
            """.trimIndent(),
            "text/html", "UTF-8", null
        )
        statusText.text = "Protection enabled · Safe Browsing on"
    }

    private fun showBlockedPage(message: String) {
        webView.loadDataWithBaseURL(
            null,
            """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{background:#090910;color:#fff;font-family:Arial;text-align:center;padding:48px 20px}
            h2{color:#b99aff}p{color:#c4c4d0;line-height:1.6}</style></head>
            <body><h2>Website blocked</h2><p>$message</p><p>Zless protection is active.</p></body></html>
            """.trimIndent(),
            "text/html", "UTF-8", null
        )
        statusText.text = "Zless protection · Navigation stopped"
    }

    private inner class SafeWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            val uri = request?.url ?: return true
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") return true
            val host = uri.host?.lowercase(Locale.ROOT) ?: return true
            if (isBlockedHost(host)) {
                showBlockedPage("This website is blocked by Zless protection.")
                return true
            }
            addressBar.setText(uri.toString())
            return false
        }

        override fun onSafeBrowsingHit(
            view: WebView?,
            request: WebResourceRequest?,
            threatType: Int,
            callback: SafeBrowsingResponse
        ) {
            callback.backToSafety(true)
            statusText.text = "Unsafe website stopped"
            Toast.makeText(this@MainActivity, "Zless blocked an unsafe page", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
