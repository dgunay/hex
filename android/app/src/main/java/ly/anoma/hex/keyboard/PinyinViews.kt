package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt
import ly.anoma.hex.R
import ly.anoma.hex.useInter

/** Labs › Keyboard › Pinyin: what the strip shows while pinyin is typed, or what may follow a pick. [spelled] is the
 * letters in syllables ("ni'hao"), empty for what follows; [candidates] best first. */
internal class PinyinShown(val spelled: String, val candidates: List<String>)

/** Labs › Keyboard › Pinyin's line in the strip's place: the letters as syllables, the candidates to scroll through
 * (the first, which space types, in bold), and ▾ to see more of them at once ([PinyinGrid]). [pick] gets the tapped
 * candidate's index. */
internal class PinyinBar(context: Context, height: Int, private val pick: (Int) -> Unit, private val expand: () -> Unit) :
    LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val ink = context.getColor(R.color.ink)
    private val quiet = context.getColor(R.color.quiet)
    private val spelled = TextView(context)
    private val scroll = HorizontalScrollView(context)
    private val row = LinearLayout(context)
    private val more = TextView(context)
    var expanded = false
        set(value) { field = value; more.text = if (value) "▴" else "▾" }

    init {
        orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(context.getColor(R.color.keyboard))
        minimumHeight = height
        spelled.apply {
            typeface = Typeface.MONOSPACE; setTextColor(quiet); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.START; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(8), 0); maxWidth = dp(140)
        }
        addView(spelled, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        scroll.isHorizontalScrollBarEnabled = false; scroll.overScrollMode = OVER_SCROLL_NEVER
        row.orientation = HORIZONTAL; row.gravity = Gravity.CENTER_VERTICAL
        scroll.addView(row, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT))
        addView(scroll, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        more.apply {
            text = "▾"; gravity = Gravity.CENTER; setTextColor(quiet); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            contentDescription = context.getString(R.string.keyboard_pinyin_more); background = pressable()
            setOnClickListener { expand() }
        }
        addView(more, LayoutParams(dp(44), LayoutParams.MATCH_PARENT))
    }

    fun show(shown: PinyinShown) {
        spelled.text = shown.spelled
        spelled.visibility = if (shown.spelled.isEmpty()) GONE else VISIBLE
        more.visibility = if (shown.spelled.isEmpty()) GONE else VISIBLE
        row.removeAllViews()
        for ((i, c) in shown.candidates.take(BAR_CANDIDATES).withIndex()) row.addView(TextView(context).apply {
            text = c; gravity = Gravity.CENTER; setTextColor(ink); setTextSize(TypedValue.COMPLEX_UNIT_DIP, CANDIDATE_SIZE)
            useInter(if (i == 0 && shown.spelled.isNotEmpty()) 650 else 450)
            setPadding(dp(12), 0, dp(12), 0); includeFontPadding = false; background = pressable()
            setOnClickListener { pick(i) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        scroll.scrollTo(0, 0)
    }

    private fun pressable() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(context.getColor(R.color.pressed)))
        addState(intArrayOf(), ColorDrawable(android.graphics.Color.TRANSPARENT))
    }
    private fun dp(v: Int) = (v * density).roundToInt()

    companion object {
        /** The candidates the line scrolls through; ▾ shows them all. */
        const val BAR_CANDIDATES = 30
        /** Han characters fill most of the strip's height, where Latin words at the strip's size would look small. */
        const val CANDIDATE_SIZE = 23f
    }
}

/** Labs › Keyboard › Pinyin's ▾: every candidate, in rows that scroll, in the keys' place. A candidate takes one to
 * [COLUMNS] cells by its length. [pick] gets the tapped candidate's index. */
internal class PinyinGrid(context: Context, private val pick: (Int) -> Unit) : ScrollView(context) {
    private val density = resources.displayMetrics.density
    private val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    init {
        isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
        setBackgroundColor(context.getColor(R.color.keyboard))
        addView(rows, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun show(candidates: List<String>) {
        rows.removeAllViews()
        var row: LinearLayout? = null
        var used = COLUMNS
        val ink = context.getColor(R.color.ink)
        val rule = context.getColor(R.color.rule)
        fun finish() { row?.let { r -> if (used < COLUMNS) r.addView(View(context), LinearLayout.LayoutParams(0, cell(), (COLUMNS - used).toFloat())) } }
        for ((i, c) in candidates.withIndex()) {
            val span = ((c.length + 1) / 2).coerceIn(1, COLUMNS)
            if (used + span > COLUMNS) {
                finish()
                row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                rows.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, cell()))
                rows.addView(View(context).apply { setBackgroundColor(rule) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
                used = 0
            }
            row!!.addView(TextView(context).apply {
                text = c; gravity = Gravity.CENTER; setTextColor(ink); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24f)
                useInter(if (i == 0) 650 else 450); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(context.getColor(R.color.pressed)))
                    addState(intArrayOf(), ColorDrawable(android.graphics.Color.TRANSPARENT))
                }
                setOnClickListener { pick(i) }
            }, LinearLayout.LayoutParams(0, cell(), span.toFloat()))
            used += span
        }
        finish()
        scrollTo(0, 0)
    }

    private fun cell() = (KeyboardMetrics.EMOJI_CELL * density).roundToInt()

    companion object { const val COLUMNS = 5 }
}
