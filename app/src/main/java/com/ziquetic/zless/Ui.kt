package com.ziquetic.zless

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Black, grey and white building blocks. */
object Ui {
    val surface = Color.rgb(20, 20, 20)
    val raised = Color.rgb(34, 34, 34)
    val outline = Color.rgb(80, 80, 80)
    val muted = Color.rgb(160, 160, 160)

    const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    fun Context.rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    fun Context.label(value: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    fun Context.iconButton(icon: Int, description: String, action: (View) -> Unit) =
        ImageButton(this).apply {
            setImageResource(icon)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener(action)
        }

    fun Context.primaryButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 15f
        setTextColor(Color.BLACK)
        background = rounded(Color.WHITE, 24)
        stateListAnimator = null
        setOnClickListener { action() }
    }

    fun Context.field(hintText: String, type: Int) = EditText(this).apply {
        hint = hintText
        textSize = 15f
        setSingleLine(true)
        inputType = type
        setTextColor(Color.WHITE)
        setHintTextColor(muted)
        setPadding(dp(18), 0, dp(18), 0)
        background = rounded(surface, 26, outline)
    }

    /** The search / address input used on the home screen and in the top bar. */
    fun Context.urlField(onSubmit: (String) -> Unit) = EditText(this).apply {
        hint = "Search or enter website"
        textSize = 15f
        setSingleLine(true)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        setSelectAllOnFocus(true)
        setTextColor(Color.WHITE)
        setHintTextColor(muted)
        setBackgroundColor(Color.TRANSPARENT)
        setPadding(dp(10), 0, dp(6), 0)
        setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || event?.action == android.view.KeyEvent.ACTION_DOWN) {
                onSubmit(text.toString())
                true
            } else false
        }
    }

    fun Context.shortcut(letter: String, name: String, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
        addView(label(letter, 21f).apply {
            gravity = Gravity.CENTER
            background = rounded(surface, 29, outline)
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        addView(label(name, 12f).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(2), dp(8), dp(2), 0)
        }, LinearLayout.LayoutParams(MATCH, WRAP))
    }
}

/** The two soft grey ribbons behind the home screen. */
class WaveView(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density
        color = Color.rgb(55, 55, 55)
    }

    override fun onDraw(canvas: Canvas) {
        ribbon(canvas, 0.74f, 0.40f)
        ribbon(canvas, 0.84f, 0.52f)
    }

    private fun ribbon(canvas: Canvas, start: Float, end: Float) {
        val w = width.toFloat()
        val h = height.toFloat()
        val thickness = h * 0.11f
        val top = Path().apply {
            moveTo(0f, h * start)
            cubicTo(w * 0.35f, h * (start - 0.17f), w * 0.60f, h * (end + 0.28f), w, h * end)
        }
        val shape = Path(top).apply {
            lineTo(w, h * end + thickness)
            cubicTo(w * 0.60f, h * (end + 0.28f) + thickness,
                w * 0.35f, h * (start - 0.17f) + thickness, 0f, h * start + thickness)
            close()
        }
        fill.shader = LinearGradient(0f, h * end, 0f, h * start + thickness,
            Color.rgb(34, 34, 34), Color.BLACK, Shader.TileMode.CLAMP)
        canvas.drawPath(shape, fill)
        canvas.drawPath(top, edge)
    }
}
