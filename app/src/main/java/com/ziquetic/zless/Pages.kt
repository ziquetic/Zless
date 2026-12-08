package com.ziquetic.zless

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.text.TextUtils
import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.ziquetic.zless.Ui.MATCH
import com.ziquetic.zless.Ui.WRAP
import com.ziquetic.zless.Ui.dp
import com.ziquetic.zless.Ui.field
import com.ziquetic.zless.Ui.iconButton
import com.ziquetic.zless.Ui.label
import com.ziquetic.zless.Ui.primaryButton
import com.ziquetic.zless.Ui.rounded
import com.ziquetic.zless.filter.UrlPolicy
import kotlin.concurrent.thread

/** History, Downloads, Settings and Profile screens. */
class Pages(
    private val activity: Activity,
    private val account: AccountStore,
    private val history: HistoryStore,
    private val downloads: Downloads,
    private val host: Host
) {
    interface Host {
        fun showPage(view: View)
        fun closePage()
        fun openAddress(url: String)
        fun logout()
    }

    // ---------------------------------------------------------------- history

    fun history(searches: Boolean = false) {
        screen("History", "Clear all", {
            withPassword("Clear all history?", "Browsing and search history will be deleted.") {
                history.clear()
                history(searches)
            }
        }) { list ->
            val switcher = LinearLayout(activity).apply {
                background = activity.rounded(Ui.surface, 22)
                setPadding(activity.dp(4), activity.dp(4), activity.dp(4), activity.dp(4))
            }
            listOf("Pages" to false, "Searches" to true).forEach { (name, value) ->
                val chosen = value == searches
                switcher.addView(activity.label(name, 14f, if (chosen) Color.BLACK else Color.WHITE).apply {
                    gravity = Gravity.CENTER
                    if (chosen) background = activity.rounded(Color.WHITE, 18)
                    setOnClickListener { history(value) }
                }, LinearLayout.LayoutParams(0, activity.dp(36), 1f))
            }
            list.addView(switcher, LinearLayout.LayoutParams(MATCH, WRAP))

            val entries = if (searches) history.searches() else history.pages()
            if (entries.isEmpty()) list.addView(note("Nothing here yet."))
            entries.forEach { entry ->
                val time = DateUtils.getRelativeTimeSpanString(entry.time).toString()
                list.addView(row(entry.title, if (searches) time else "$time  ·  ${entry.value}") {
                    host.closePage()
                    host.openAddress(if (searches) UrlPolicy.searchUrl(entry.value) else entry.value)
                })
            }
        }
    }

    // ---------------------------------------------------------------- downloads

    fun downloads() {
        screen("Downloads", "Refresh", { downloads() }) { list ->
            val items = downloads.list()
            if (items.isEmpty()) {
                list.addView(note(
                    "No downloads yet. Zless saves PDFs, pictures, documents, audio and video. " +
                        "Apps (APK) are blocked."
                ))
            }
            items.forEach { item ->
                val state = when (item.status) {
                    DownloadManager.STATUS_SUCCESSFUL -> "Done"
                    DownloadManager.STATUS_FAILED -> "Failed"
                    DownloadManager.STATUS_RUNNING -> "Downloading"
                    else -> "Waiting"
                }
                val size = if (item.bytes > 0) "  ·  " + Formatter.formatShortFileSize(activity, item.bytes) else ""
                val line = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
                line.addView(row(item.name, state + size) {
                    if (item.status != DownloadManager.STATUS_SUCCESSFUL) {
                        toast("This file is not ready")
                    } else if (!downloads.open(item.id)) {
                        toast("No app on this phone can open this file")
                    }
                }, LinearLayout.LayoutParams(0, WRAP, 1f))
                line.addView(activity.iconButton(R.drawable.ic_close, "Delete file") {
                    AlertDialog.Builder(activity)
                        .setTitle("Delete this file?")
                        .setMessage(item.name)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ ->
                            downloads.delete(item.id)
                            downloads()
                        }
                        .show()
                }, LinearLayout.LayoutParams(activity.dp(44), activity.dp(48)))
                list.addView(line)
            }
        }
    }

    // ---------------------------------------------------------------- settings and profile

    fun settings() {
        screen("Settings") { list ->
            list.addView(heading("Account"))
            list.addView(row("Profile", account.email) { profile() })
            list.addView(row("Change password", null) { changePassword() })
            list.addView(heading("Privacy"))
            list.addView(row("History", "Pages and searches saved on this phone") { history() })
            list.addView(row("Clear cookies and site data", "Signs you out of websites") {
                clearSiteData()
                toast("Cookies and site data cleared")
            })
            list.addView(heading("Safety"))
            list.addView(row("Safety info", "What Zless blocks, and its limits") { safetyInfo() })
            list.addView(heading("About"))
            val version = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName
            list.addView(row("Zless", "Version $version", null))
            list.addView(row("Log out", null) { host.logout() })
        }
    }

    fun profile() {
        screen("Profile") { list ->
            list.gravity = Gravity.CENTER_HORIZONTAL
            val letter = account.email.take(1).uppercase()
            list.addView(activity.label(letter, 34f, Color.BLACK).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                background = activity.rounded(Color.WHITE, 44)
            }, LinearLayout.LayoutParams(activity.dp(88), activity.dp(88)).apply { topMargin = activity.dp(24) })
            list.addView(activity.label(account.email, 17f).apply {
                gravity = Gravity.CENTER
                setPadding(0, activity.dp(16), 0, activity.dp(6))
            })
            list.addView(activity.label("This account stays only on this phone.", 13f, Ui.muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, activity.dp(28))
            })
            val size = LinearLayout.LayoutParams(MATCH, activity.dp(50)).apply { bottomMargin = activity.dp(12) }
            list.addView(activity.primaryButton("Settings") { settings() }, size)
            list.addView(activity.primaryButton("Log out") { host.logout() }, LinearLayout.LayoutParams(size))
        }
    }

    fun clearSiteData() {
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
    }

    private fun safetyInfo() {
        AlertDialog.Builder(activity)
            .setTitle("Safety info")
            .setMessage(
                "Zless checks website names with Cloudflare's family filter, blocks some " +
                    "18+ platforms and AI chat, uses strict safe search and only downloads " +
                    "ordinary files.\n\nHistory is saved only on this phone. Searches go to " +
                    "DuckDuckGo and website names go to Cloudflare so pages can be found and " +
                    "checked.\n\nNo filter is perfect. If you see something wrong, close it and " +
                    "tell a parent or trusted adult."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun changePassword() {
        val current = passwordField("Current password")
        val next = passwordField("New password (8+ characters)")
        val again = passwordField("New password again")
        val box = column().apply {
            setPadding(activity.dp(20), activity.dp(12), activity.dp(20), 0)
            listOf(current, next, again).forEach {
                addView(it, LinearLayout.LayoutParams(MATCH, activity.dp(50)).apply { bottomMargin = activity.dp(10) })
            }
        }
        AlertDialog.Builder(activity)
            .setTitle("Change password")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val secret = next.text.toString()
                when {
                    secret.length < 8 -> toast("New password needs at least 8 characters")
                    secret != again.text.toString() -> toast("The new passwords do not match")
                    else -> checkPassword(current.text.toString()) {
                        thread {
                            account.changePassword(secret)
                            activity.runOnUiThread { toast("Password changed") }
                        }
                    }
                }
            }
            .show()
    }

    private fun withPassword(title: String, message: String, action: () -> Unit) {
        val password = passwordField("Password")
        val box = FrameLayout(activity).apply {
            setPadding(activity.dp(20), activity.dp(12), activity.dp(20), 0)
            addView(password, FrameLayout.LayoutParams(MATCH, activity.dp(52)))
        }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage("$message Enter your password.")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("OK") { _, _ -> checkPassword(password.text.toString(), action) }
            .show()
    }

    private fun checkPassword(secret: String, action: () -> Unit) {
        val wait = account.lockSecondsLeft()
        if (wait > 0) {
            toast("Too many tries. Wait $wait seconds.")
            return
        }
        thread {
            val ok = account.verifyPassword(secret)
            account.recordAttempt(ok)
            activity.runOnUiThread {
                if (activity.isDestroyed || !account.loggedIn) return@runOnUiThread
                if (ok) action() else toast("Wrong password")
            }
        }
    }

    // ---------------------------------------------------------------- building blocks

    private fun screen(
        title: String,
        actionName: String? = null,
        action: (() -> Unit)? = null,
        content: (LinearLayout) -> Unit
    ) {
        val screen = column().apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
            isFocusableInTouchMode = true
        }
        val header = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(activity.dp(4), activity.dp(4), activity.dp(16), activity.dp(4))
        }
        header.addView(activity.iconButton(R.drawable.ic_close, "Close") { host.closePage() },
            LinearLayout.LayoutParams(activity.dp(48), activity.dp(48)))
        header.addView(activity.label(title, 20f), LinearLayout.LayoutParams(0, WRAP, 1f))
        if (actionName != null && action != null) {
            header.addView(activity.label(actionName, 14f).apply {
                setPadding(activity.dp(12), activity.dp(12), 0, activity.dp(12))
                setOnClickListener { action() }
            })
        }
        screen.addView(header)

        val list = column().apply { setPadding(activity.dp(18), activity.dp(4), activity.dp(18), activity.dp(24)) }
        content(list)
        screen.addView(ScrollView(activity).apply { addView(list) }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        host.showPage(screen)
        screen.requestFocus()
    }

    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private fun row(title: String, detail: String?, action: (() -> Unit)?): LinearLayout {
        val row = column().apply {
            setPadding(0, activity.dp(12), 0, activity.dp(12))
            if (action != null) {
                isClickable = true
                setOnClickListener { action() }
            }
        }
        row.addView(activity.label(title, 15f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (detail != null) {
            row.addView(activity.label(detail, 12f, Ui.muted).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        return row
    }

    private fun heading(text: String) = activity.label(text, 12f, Ui.muted).apply {
        setPadding(0, activity.dp(18), 0, 0)
    }

    private fun note(text: String) = activity.label(text, 14f, Ui.muted).apply {
        setPadding(0, activity.dp(24), 0, 0)
    }

    private fun passwordField(hint: String): EditText =
        activity.field(hint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }
}
