package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

/** The Hex menu's Macros page (Labs › Keyboard › Macros): a line saying a tap pastes, with Edit at its end (Hex's
 * Macros settings), then each macro on a key-coloured tile in the person's order, its name over the start of its text.
 * A tap types the whole text and closes the menu. With none saved, the page says so and offers Add macros. */
internal class MacrosPage(private val context: Context, private val body: LinearLayout,
                          private val list: () -> List<Macro>, private val paste: (String) -> Unit,
                          private val edit: () -> Unit) {
    private val density = context.resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)

    fun fill() {
        val macros = list()
        if (macros.isEmpty()) {
            body.addView(text(s(R.string.keyboard_macros_empty), 14f, 450, R.color.quiet).apply {
                gravity = Gravity.CENTER; setPadding(dp(16f), dp(28f), dp(16f), dp(8f))
            }, LinearLayout.LayoutParams(-1, -2))
            body.addView(action(R.string.keyboard_macros_add), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
            return
        }
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(40f); setPadding(dp(16f), 0, dp(4f), 0)
        }
        line.addView(text(s(R.string.keyboard_macros_hint), 13f, 450, R.color.quiet).apply { maxLines = 2 },
            LinearLayout.LayoutParams(0, -2, 1f))
        line.addView(action(R.string.keyboard_macros_edit))
        body.addView(line, LinearLayout.LayoutParams(-1, -2))
        macros.forEach(::tile)
        body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
    }

    private fun tile(macro: Macro) {
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; background = keyShape()
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f)); minimumHeight = dp(44f); gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            contentDescription = if (macro.name.isBlank()) macro.text else macro.name + ", " + macro.text
            setOnClickListener { paste(macro.text) }
        }
        val named = macro.name.isNotBlank()
        if (named) tile.addView(text(macro.name, 15f, 500, R.color.ink).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        tile.addView(text(ClipboardRules.preview(macro.text), if (named) 13f else 15f, 450, if (named) R.color.quiet else R.color.ink).apply {
            maxLines = if (named) 2 else 3; ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            if (named) setPadding(0, dp(3f), 0, 0)
        })
        body.addView(tile, LinearLayout.LayoutParams(-1, -2).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; topMargin = dp(KeyboardMetrics.GAP)
        })
    }

    /** A key's own look, as the clipboard's tiles: its colour and corner, darker while pressed. */
    private fun keyShape(): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(context.getColor(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            addState(intArrayOf(), shape(R.color.key))
        }
    }

    private fun action(label: Int) = text(s(label), 15f, 500, R.color.ink).apply {
        gravity = Gravity.CENTER; minWidth = dp(48f); minHeight = dp(44f); setPadding(dp(12f), 0, dp(12f), 0)
        isFocusable = true; setOnClickListener { edit() }
    }

    private fun text(value: String, size: Float, weight: Int, color: Int) = TextView(context).apply {
        text = value; setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); useInter(weight); includeFontPadding = false
        setTextColor(context.getColor(color))
    }
}
