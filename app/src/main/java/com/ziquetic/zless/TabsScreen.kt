package com.ziquetic.zless

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import com.ziquetic.zless.Ui.MATCH
import com.ziquetic.zless.Ui.WRAP
import com.ziquetic.zless.Ui.dp
import com.ziquetic.zless.Ui.field
import com.ziquetic.zless.Ui.iconButton
import com.ziquetic.zless.Ui.label
import com.ziquetic.zless.Ui.rounded

/** Full-screen grid of open tabs. The active tab has a white card. */
class TabsScreen(
    private val context: Context,
    private val tabs: List<Tab>,
    private val active: Tab,
    private val actions: Actions
) {
    interface Actions {
        fun selectTab(tab: Tab)
        fun closeFromSwitcher(tab: Tab)
        fun newFromSwitcher()
        fun closeAllTabs()
        fun closePage()
    }

    private val grid = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(10), 0, context.dp(10), context.dp(16))
    }

    fun build(): View = with(context) {
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            isClickable = true
            // Takes focus so the keyboard does not open on the search box by itself.
            isFocusableInTouchMode = true
        }

        val header = FrameLayout(this)
        val add = label("+", 28f, Color.BLACK).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = rounded(Color.WHITE, 14)
            contentDescription = "New tab"
            setOnClickListener { actions.newFromSwitcher() }
        }
        header.addView(add, FrameLayout.LayoutParams(dp(46), dp(46), Gravity.START or Gravity.CENTER_VERTICAL))

        val count = label(tabs.size.toString(), 14f).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.TRANSPARENT, 7, Color.WHITE)
        }
        val pill = FrameLayout(this).apply {
            background = rounded(Ui.raised, 22)
            contentDescription = "Back to the open tab"
            setOnClickListener { actions.closePage() }
            addView(count, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        }
        header.addView(pill, FrameLayout.LayoutParams(dp(76), dp(44), Gravity.CENTER))
        header.addView(iconButton(R.drawable.ic_more, "Tab options") { anchor ->
            PopupMenu(this, anchor).apply {
                menu.add("Close all tabs")
                setOnMenuItemClickListener {
                    actions.closeAllTabs()
                    true
                }
                show()
            }
        }, FrameLayout.LayoutParams(dp(44), dp(46), Gravity.END or Gravity.CENTER_VERTICAL))
        screen.addView(header, LinearLayout.LayoutParams(MATCH, dp(64)).apply {
            leftMargin = dp(16)
            rightMargin = dp(8)
        })

        val search = field("Search your tabs", InputType.TYPE_CLASS_TEXT)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = fill(s?.toString().orEmpty())
        })
        screen.addView(search, LinearLayout.LayoutParams(MATCH, dp(50)).apply {
            setMargins(dp(16), dp(4), dp(16), dp(12))
        })

        fill("")
        screen.addView(ScrollView(this).apply { addView(grid) }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        screen.requestFocus()
        screen
    }

    private fun fill(filter: String) {
        grid.removeAllViews()
        val shown = tabs.filter {
            filter.isBlank() || name(it).contains(filter.trim(), true) ||
                it.url.orEmpty().contains(filter.trim(), true)
        }
        if (shown.isEmpty()) {
            grid.addView(context.label("No matching tabs.", 14f, Ui.muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, context.dp(32), 0, 0)
            })
        }
        shown.chunked(2).forEach { pair ->
            val row = LinearLayout(context)
            pair.forEach { row.addView(card(it), cardParams()) }
            if (pair.size == 1) row.addView(View(context), cardParams())
            grid.addView(row)
        }
    }

    private fun cardParams() = LinearLayout.LayoutParams(0, WRAP, 1f).apply {
        setMargins(context.dp(6), context.dp(6), context.dp(6), context.dp(6))
    }

    private fun name(tab: Tab) =
        if (tab.url == null) "New tab" else tab.title.ifBlank { tab.url.orEmpty() }

    private fun card(tab: Tab): View = with(context) {
        val selected = tab === active
        val ink = if (selected) Color.BLACK else Color.WHITE
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(if (selected) Color.WHITE else Ui.raised, 18)
            setPadding(dp(6), 0, dp(6), dp(6))
            isClickable = true
            setOnClickListener { actions.selectTab(tab) }
        }

        val title = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val icon = tab.icon
        val mark: View = if (icon != null) {
            ImageView(this).apply { setImageBitmap(icon) }
        } else if (tab.url == null) {
            ImageView(this).apply { setImageResource(R.drawable.ic_zless) }
        } else {
            label(name(tab).removePrefix("https://").removePrefix("www.").take(1).uppercase(), 12f, ink).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
        }
        title.addView(mark, LinearLayout.LayoutParams(dp(20), dp(20)).apply { leftMargin = dp(4) })
        title.addView(label(name(tab), 13f, ink).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        title.addView(iconButton(R.drawable.ic_close, "Close tab") { actions.closeFromSwitcher(tab) }.apply {
            setColorFilter(ink)
        }, LinearLayout.LayoutParams(dp(36), dp(40)))
        card.addView(title)

        val preview = FrameLayout(this).apply {
            background = rounded(Color.BLACK, 14)
            clipToOutline = true
        }
        val picture = tab.thumbnail
        if (picture != null) {
            preview.addView(ImageView(this).apply {
                setImageBitmap(picture)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        } else {
            val text = when {
                tab.blocked != null -> "Blocked"
                tab.url == null -> "Zless"
                else -> name(tab)
            }
            preview.addView(label(text, 13f, Ui.muted).apply {
                gravity = Gravity.CENTER
                maxLines = 2
                setPadding(dp(8), 0, dp(8), 0)
            }, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        card.addView(preview, LinearLayout.LayoutParams(MATCH, dp(190)))
        card
    }
}
