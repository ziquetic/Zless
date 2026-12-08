package com.ziquetic.zless

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.text.format.DateUtils
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.ziquetic.zless.Ui.MATCH
import com.ziquetic.zless.Ui.WRAP
import com.ziquetic.zless.Ui.dp
import com.ziquetic.zless.Ui.field
import com.ziquetic.zless.Ui.iconButton
import com.ziquetic.zless.Ui.label
import com.ziquetic.zless.Ui.primaryButton
import com.ziquetic.zless.Ui.rounded
import com.ziquetic.zless.Ui.shortcut
import com.ziquetic.zless.Ui.urlField
import com.ziquetic.zless.filter.UrlPolicy
import kotlin.concurrent.thread

class MainActivity : Activity(), Browser.Listener {
    private lateinit var account: AccountStore
    private lateinit var history: HistoryStore
    private lateinit var root: FrameLayout

    // Browser screen, present only while logged in.
    private var browser: Browser? = null
    private val tabs = ArrayList<Tab>()
    private var current = 0
    private lateinit var topBar: View
    private lateinit var homeView: View
    private lateinit var homeSearch: EditText
    private lateinit var webHolder: FrameLayout
    private lateinit var blockView: View
    private lateinit var blockText: TextView
    private lateinit var address: EditText
    private lateinit var lock: ImageView
    private lateinit var tabCount: TextView
    private lateinit var progress: ProgressBar

    private var historyView: View? = null
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var pendingUrl: String? = null

    private val tab: Tab get() = tabs[current]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        account = AccountStore(this)
        history = HistoryStore(this)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        applySystemInsets(root)
        setContentView(root)
        pendingUrl = linkFrom(intent)
        if (account.exists && account.loggedIn) showBrowser() else showAuth()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = linkFrom(intent) ?: return
        if (browser == null) {
            pendingUrl = url
        } else {
            closeHistory()
            if (tab.url != null) newTab()
            browser?.open(tab, url)
        }
    }

    private fun linkFrom(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val url = intent.dataString ?: return null
        return url.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    // ---------------------------------------------------------------- login

    private fun showAuth() {
        val signingUp = !account.exists
        root.removeAllViews()

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(48), dp(28), dp(28))
        }
        column.addView(ImageView(this).apply { setImageResource(R.drawable.ic_zless) },
            LinearLayout.LayoutParams(dp(76), dp(76)))
        column.addView(label("Zless", 32f).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(10), 0, 0)
        })
        column.addView(label("Safer browsing for under-18s", 13f, Ui.muted).apply {
            setPadding(0, dp(4), 0, dp(32))
        })

        val email = field("Email", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val passwordType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val password = field("Password", passwordType)
        val confirm = field("Confirm password", passwordType)
        val error = label("", 13f).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(10))
        }
        fun rowParams() = LinearLayout.LayoutParams(MATCH, dp(52)).apply { bottomMargin = dp(12) }
        column.addView(email, rowParams())
        column.addView(password, rowParams())
        if (signingUp) column.addView(confirm, rowParams())
        column.addView(error, LinearLayout.LayoutParams(MATCH, WRAP))

        lateinit var submit: Button
        submit = primaryButton(if (signingUp) "Create account" else "Log in") {
            val mail = email.text.toString().trim()
            val secret = password.text.toString()
            val problem = when {
                !Patterns.EMAIL_ADDRESS.matcher(mail).matches() -> "Enter a valid email address."
                secret.length < 8 -> "Password needs at least 8 characters."
                signingUp && secret != confirm.text.toString() -> "The two passwords do not match."
                !signingUp && account.lockSecondsLeft() > 0 ->
                    "Too many tries. Wait ${account.lockSecondsLeft()} seconds."
                else -> null
            }
            if (problem != null) {
                error.text = problem
                return@primaryButton
            }
            submit.isEnabled = false
            error.text = "Please wait..."
            thread {
                val ok = if (signingUp) {
                    account.create(mail, secret)
                    true
                } else {
                    account.verify(mail, secret).also { account.recordAttempt(it) }
                }
                runOnUiThread {
                    if (isDestroyed || browser != null) return@runOnUiThread
                    if (ok) {
                        account.loggedIn = true
                        hideKeyboard()
                        showBrowser()
                    } else {
                        submit.isEnabled = true
                        error.text = "Wrong email or password."
                    }
                }
            }
        }
        column.addView(submit, LinearLayout.LayoutParams(MATCH, dp(52)))
        column.addView(label(
            "Your account stays only on this phone. There is no password reset, so keep it safe.",
            12f, Ui.muted
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })

        root.addView(ScrollView(this).apply { addView(column) }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun logout() {
        account.loggedIn = false
        tabs.forEach { browser?.destroy(it) }
        tabs.clear()
        browser?.shutdown()
        browser = null
        historyView = null
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        showAuth()
    }

    // ---------------------------------------------------------------- browser screen

    private fun showBrowser() {
        root.removeAllViews()
        browser = Browser(this, history, this)
        tabs.clear()
        tabs.add(Tab())
        current = 0

        val screen = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        topBar = buildTopBar()
        screen.addView(topBar, LinearLayout.LayoutParams(MATCH, dp(60)))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            visibility = View.INVISIBLE
        }
        screen.addView(progress, LinearLayout.LayoutParams(MATCH, dp(3)))

        val content = FrameLayout(this)
        homeView = buildHome()
        webHolder = FrameLayout(this)
        blockView = buildBlockView()
        content.addView(homeView, FrameLayout.LayoutParams(MATCH, MATCH))
        content.addView(webHolder, FrameLayout.LayoutParams(MATCH, MATCH))
        content.addView(blockView, FrameLayout.LayoutParams(MATCH, MATCH))
        screen.addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(screen, FrameLayout.LayoutParams(MATCH, MATCH))

        render()
        pendingUrl?.let { browser?.open(tab, it) }
        pendingUrl = null
    }

    private fun buildTopBar(): View {
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(4), dp(6))
        }
        bar.addView(iconButton(R.drawable.ic_home, "Home") { browser?.goHome(tab) },
            LinearLayout.LayoutParams(dp(46), MATCH))

        val pill = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Ui.raised, 24)
            setPadding(dp(12), 0, dp(4), 0)
        }
        lock = ImageView(this).apply { setImageResource(R.drawable.ic_lock) }
        pill.addView(lock, LinearLayout.LayoutParams(dp(18), dp(18)))
        address = urlField { submit(it) }
        pill.addView(address, LinearLayout.LayoutParams(0, MATCH, 1f))
        bar.addView(pill, LinearLayout.LayoutParams(0, MATCH, 1f))

        tabCount = label("1", 13f).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.TRANSPARENT, 6, Color.WHITE)
        }
        val tabsButton = FrameLayout(this).apply {
            contentDescription = "Tabs"
            isClickable = true
            setOnClickListener { showTabs() }
            addView(tabCount, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }
        bar.addView(tabsButton, LinearLayout.LayoutParams(dp(46), MATCH))
        bar.addView(iconButton(R.drawable.ic_more, "Menu") { showPageMenu(it) },
            LinearLayout.LayoutParams(dp(40), MATCH))
        return bar
    }

    private fun buildHome(): View {
        val home = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
        }
        home.addView(WaveView(this), FrameLayout.LayoutParams(MATCH, MATCH))

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), 0)
        }

        val header = FrameLayout(this)
        header.addView(iconButton(R.drawable.ic_menu, "Menu") { showHomeMenu(it) },
            FrameLayout.LayoutParams(dp(44), dp(52), Gravity.START or Gravity.CENTER_VERTICAL))
        val brand = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        brand.addView(ImageView(this).apply { setImageResource(R.drawable.ic_zless) },
            LinearLayout.LayoutParams(dp(40), dp(40)))
        brand.addView(label("Zless", 28f).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), 0, 0, 0)
        })
        header.addView(brand, FrameLayout.LayoutParams(WRAP, dp(52), Gravity.CENTER))
        header.addView(iconButton(R.drawable.ic_more, "More") { showPageMenu(it) },
            FrameLayout.LayoutParams(dp(44), dp(52), Gravity.END or Gravity.CENTER_VERTICAL))
        column.addView(header, LinearLayout.LayoutParams(MATCH, dp(56)))

        val search = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Ui.surface, 28, Ui.outline)
            setPadding(dp(16), 0, dp(8), 0)
        }
        search.addView(ImageView(this).apply { setImageResource(R.drawable.ic_search) },
            LinearLayout.LayoutParams(dp(24), dp(24)))
        homeSearch = urlField { submit(it) }
        search.addView(homeSearch, LinearLayout.LayoutParams(0, MATCH, 1f))
        search.addView(
            iconButton(R.drawable.ic_arrow, "Go") { submit(homeSearch.text.toString()) }.apply {
                background = rounded(Ui.raised, 20)
            },
            LinearLayout.LayoutParams(dp(40), dp(40))
        )
        column.addView(search, LinearLayout.LayoutParams(MATCH, dp(56)).apply { topMargin = dp(14) })

        val row = LinearLayout(this)
        listOf(
            Triple("W", "Wikipedia", "https://www.wikipedia.org/"),
            Triple("K", "Khan Academy", "https://www.khanacademy.org/"),
            Triple("G", "GitHub", "https://github.com/"),
            Triple("M", "Mozilla", "https://www.mozilla.org/")
        ).forEach { (letter, name, url) ->
            row.addView(shortcut(letter, name) { browser?.open(tab, url) },
                LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        column.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(36) })

        home.addView(column, FrameLayout.LayoutParams(MATCH, WRAP))
        return home
    }

    private fun buildBlockView(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(dp(32), dp(32), dp(32), dp(32))
            isClickable = true
        }
        column.addView(ImageView(this).apply { setImageResource(R.drawable.ic_lock) },
            LinearLayout.LayoutParams(dp(56), dp(56)))
        column.addView(label("Page blocked", 22f).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(18), 0, dp(10))
        })
        blockText = label("", 15f, Ui.muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(28))
        }
        column.addView(blockText)
        column.addView(primaryButton("Go back") { browser?.dismissBlock(tab) },
            LinearLayout.LayoutParams(dp(180), dp(48)))
        return column
    }

    private fun submit(text: String) {
        val typed = UrlPolicy.fromInput(text) ?: return
        typed.query?.let { history.addSearch(it) }
        hideKeyboard()
        address.clearFocus()
        homeSearch.clearFocus()
        browser?.open(tab, typed.url)
    }

    private fun render() {
        val shown = tab
        val onHome = shown.url == null && shown.blocked == null
        topBar.visibility = if (onHome) View.GONE else View.VISIBLE
        homeView.visibility = if (onHome) View.VISIBLE else View.GONE
        webHolder.visibility = if (onHome) View.GONE else View.VISIBLE
        blockView.visibility = if (shown.blocked != null) View.VISIBLE else View.GONE
        blockText.text = shown.blocked.orEmpty()
        if (onHome) {
            progress.visibility = View.INVISIBLE
            homeSearch.setText("")
        }

        val web = shown.web
        if (web == null) {
            webHolder.removeAllViews()
        } else if (web.parent !== webHolder) {
            webHolder.removeAllViews()
            webHolder.addView(web, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        if (!address.hasFocus()) address.setText(shown.url.orEmpty())
        lock.visibility =
            if (shown.blocked == null && shown.url?.startsWith("https://") == true) View.VISIBLE
            else View.INVISIBLE
        tabCount.text = tabs.size.toString()
    }

    override fun onTabChanged(tab: Tab) {
        if (browser != null && tabs.getOrNull(current) === tab) render()
    }

    override fun onProgress(tab: Tab, percent: Int) {
        if (browser == null || tabs.getOrNull(current) !== tab) return
        progress.progress = percent
        progress.visibility = if (percent < 100 && tab.url != null) View.VISIBLE else View.INVISIBLE
    }

    override fun onFullscreen(view: View?, callback: WebChromeClient.CustomViewCallback?) {
        fullscreenView?.let { root.removeView(it) }
        fullscreenView = view
        if (view != null) {
            fullscreenCallback = callback
            view.setBackgroundColor(Color.BLACK)
            root.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        } else {
            fullscreenCallback = null
        }
    }

    // ---------------------------------------------------------------- tabs and menus

    private fun newTab() {
        if (tabs.size >= MAX_TABS) {
            Toast.makeText(this, "Close a tab first (limit $MAX_TABS)", Toast.LENGTH_SHORT).show()
            return
        }
        tabs.add(Tab())
        switchTo(tabs.lastIndex)
    }

    private fun switchTo(index: Int) {
        tabs.getOrNull(current)?.web?.onPause()
        current = index
        tab.web?.onResume()
        progress.visibility = View.INVISIBLE
        address.clearFocus()
        render()
    }

    private fun closeTab(closing: Tab) {
        val index = tabs.indexOf(closing)
        if (index < 0) return
        val shown = tab
        browser?.destroy(closing)
        tabs.removeAt(index)
        if (tabs.isEmpty()) tabs.add(Tab())
        val next = tabs.indexOf(shown).takeIf { it >= 0 } ?: index.coerceAtMost(tabs.lastIndex)
        current = next
        switchTo(next)
    }

    private fun showTabs() {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Tabs")
            .setView(ScrollView(this).apply { addView(list) })
            .setPositiveButton("New tab") { _, _ -> newTab() }
            .setNegativeButton("Close", null)
            .create()
        tabs.forEachIndexed { index, item ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            val name = if (item.url == null) "Home" else item.title.ifBlank { item.url.orEmpty() }
            row.addView(label(name, 15f, if (index == current) Color.WHITE else Ui.muted).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
                if (index == current) typeface = Typeface.DEFAULT_BOLD
                setOnClickListener {
                    dialog.dismiss()
                    switchTo(tabs.indexOf(item))
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
            row.addView(iconButton(R.drawable.ic_close, "Close tab") {
                dialog.dismiss()
                closeTab(item)
                showTabs()
            }, LinearLayout.LayoutParams(dp(44), dp(48)))
            list.addView(row)
        }
        dialog.show()
    }

    private fun showHomeMenu(anchor: View) = popup(anchor, listOf(
        "History" to { showHistory(searches = false) },
        "Search history" to { showHistory(searches = true) },
        "Safety info" to { showSafetyInfo() },
        "Log out" to { logout() }
    ))

    private fun showPageMenu(anchor: View) {
        val items = ArrayList<Pair<String, () -> Unit>>()
        items.add("New tab" to { newTab() })
        items.add("Tabs (${tabs.size})" to { showTabs() })
        val web = tab.web
        if (web != null && tab.blocked == null) {
            if (web.canGoBack()) items.add("Back" to { web.goBack() })
            if (web.canGoForward()) items.add("Forward" to { web.goForward() })
            items.add("Reload" to { web.reload() })
        }
        items.add("History" to { showHistory(searches = false) })
        items.add("Log out" to { logout() })
        popup(anchor, items)
    }

    private fun popup(anchor: View, items: List<Pair<String, () -> Unit>>) {
        val menu = PopupMenu(this, anchor)
        items.forEachIndexed { index, item -> menu.menu.add(0, index, index, item.first) }
        menu.setOnMenuItemClickListener {
            items[it.itemId].second()
            true
        }
        menu.show()
    }

    private fun showSafetyInfo() {
        AlertDialog.Builder(this)
            .setTitle("Safety info")
            .setMessage(
                "Zless checks website names with Cloudflare's family filter, blocks some " +
                    "18+ platforms and uses strict safe search.\n\nHistory is saved only on this " +
                    "phone. Searches go to DuckDuckGo and website names go to Cloudflare so the " +
                    "pages can be found and checked.\n\nNo filter is perfect. If you see something " +
                    "wrong, close it and tell a parent or trusted adult."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    // ---------------------------------------------------------------- history

    private fun showHistory(searches: Boolean) {
        closeHistory()
        hideKeyboard()
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            isClickable = true
            isFocusableInTouchMode = true
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(16), dp(4))
        }
        header.addView(iconButton(R.drawable.ic_close, "Close") { closeHistory() },
            LinearLayout.LayoutParams(dp(48), dp(48)))
        header.addView(label(if (searches) "Search history" else "History", 20f),
            LinearLayout.LayoutParams(0, WRAP, 1f))
        header.addView(label("Clear all", 14f).apply {
            setPadding(dp(12), dp(12), 0, dp(12))
            setOnClickListener { confirmClear(searches) }
        })
        screen.addView(header)

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), 0, dp(18), dp(18))
        }
        val entries = if (searches) history.searches() else history.pages()
        if (entries.isEmpty()) {
            list.addView(label("Nothing here yet.", 14f, Ui.muted).apply { setPadding(0, dp(24), 0, 0) })
        }
        entries.forEach { entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12), 0, dp(12))
                isClickable = true
                setOnClickListener {
                    closeHistory()
                    browser?.open(tab, if (searches) UrlPolicy.searchUrl(entry.value) else entry.value)
                }
            }
            val time = DateUtils.getRelativeTimeSpanString(entry.time).toString()
            row.addView(label(entry.title, 15f).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            row.addView(label(if (searches) time else "$time  ·  ${entry.value}", 12f, Ui.muted).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            list.addView(row)
        }
        screen.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        root.addView(screen, FrameLayout.LayoutParams(MATCH, MATCH))
        screen.requestFocus()
        historyView = screen
    }

    /** Clearing asks for the password, so history cannot be wiped by anyone holding the phone. */
    private fun confirmClear(searches: Boolean) {
        val password = field("Password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val box = FrameLayout(this).apply {
            setPadding(dp(20), dp(12), dp(20), 0)
            addView(password, FrameLayout.LayoutParams(MATCH, dp(52)))
        }
        AlertDialog.Builder(this)
            .setTitle("Clear all history?")
            .setMessage("Browsing and search history will be deleted. Enter your password.")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Clear") { _, _ ->
                val wait = account.lockSecondsLeft()
                if (wait > 0) {
                    Toast.makeText(this, "Too many tries. Wait $wait seconds.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val secret = password.text.toString()
                thread {
                    val ok = account.verifyPassword(secret)
                    account.recordAttempt(ok)
                    runOnUiThread {
                        if (isDestroyed || browser == null) return@runOnUiThread
                        if (ok) {
                            history.clear()
                            if (historyView != null) showHistory(searches)
                        } else {
                            Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .show()
    }

    private fun closeHistory() {
        historyView?.let { root.removeView(it) }
        historyView = null
    }

    // ---------------------------------------------------------------- system

    @Suppress("DEPRECATION")
    private fun applySystemInsets(view: View) {
        view.setOnApplyWindowInsetsListener { target, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or
                        WindowInsets.Type.displayCutout() or
                        WindowInsets.Type.ime()
                )
                target.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsets.CONSUMED
            } else {
                target.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                )
                insets.consumeSystemWindowInsets()
            }
        }
    }

    private fun hideKeyboard() {
        val keyboard = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        keyboard.hideSoftInputFromWindow(root.windowToken, 0)
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        val web = tabs.getOrNull(current)?.web
        when {
            fullscreenView != null -> {
                fullscreenCallback?.onCustomViewHidden()
                onFullscreen(null, null)
            }
            historyView != null -> closeHistory()
            browser == null -> super.onBackPressed()
            tab.blocked != null -> browser?.dismissBlock(tab)
            web != null && web.canGoBack() -> web.goBack()
            tab.url != null -> browser?.goHome(tab)
            tabs.size > 1 -> closeTab(tab)
            else -> super.onBackPressed()
        }
    }

    override fun onPause() {
        tabs.getOrNull(current)?.web?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        tabs.getOrNull(current)?.web?.onResume()
    }

    override fun onDestroy() {
        tabs.forEach { browser?.destroy(it) }
        browser?.shutdown()
        browser = null
        history.close()
        super.onDestroy()
    }

    private companion object {
        const val MAX_TABS = 8
    }
}
