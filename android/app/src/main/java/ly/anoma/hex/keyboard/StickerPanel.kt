package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import kotlin.math.roundToInt
import ly.anoma.hex.R
import ly.anoma.hex.stickers.StickerShareActivity
import ly.anoma.hex.stickers.Stickers
import ly.anoma.hex.useInter

/** Labs › Keyboard › Stickers in the keys' place: a line with ABC, what a tap does and, while an image is copied, Save
 * copied image; then ＋ (Your stickers in Hex) and the stickers, the last used first. A tap sends one and a hold offers
 * to remove it. */
internal class StickerPanel(context: Context, private val ime: HexKeyboard, private val close: () -> Unit) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val ink = context.getColor(R.color.ink)
    private val quiet = context.getColor(R.color.quiet)
    private val hint = text(13f, 450, quiet).apply { maxLines = 2; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
    private val first = action()
    private val second = action()
    private var files = emptyList<File>()
    /** The copy already saved from here (its time), so Save copied image goes. */
    private var savedCopy = 0L
    private val cells = object : BaseAdapter() {
        override fun getCount() = files.size + 1
        override fun getItem(i: Int): Any? = files.getOrNull(i - 1)
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup) = ((old as? ImageView) ?: cell()).also { bind(it, i) }
    }
    private val grid = GridView(context).apply {
        numColumns = GridView.AUTO_FIT; columnWidth = dp(CELL); stretchMode = GridView.STRETCH_COLUMN_WIDTH
        isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
        selector = ColorDrawable(android.graphics.Color.TRANSPARENT)
        adapter = cells
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(context.getColor(R.color.keyboard))
        val line = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val letters = action().apply {
            text = context.getString(R.string.keyboard_letters_label)
            contentDescription = context.getString(R.string.keyboard_letters)
            visibility = VISIBLE; setOnClickListener { press(); close() }
        }
        line.addView(letters, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        line.addView(hint, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        line.addView(first, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        line.addView(second, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        addView(line, LayoutParams(LayoutParams.MATCH_PARENT, dp(LINE)))
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    fun open() { load(); grid.setSelection(0); idle(); offerUndo() }

    /** The sticker Save copied stickers kept since the panel was last open: said once, with Undo. */
    private fun offerUndo() {
        val file = Stickers.fromCopy?.takeIf { it in files } ?: return
        Stickers.fromCopy = null
        hint.text = context.getString(R.string.keyboard_stickers_copy_kept)
        offer(first, R.string.words_undo) { Stickers.remove(context, file); load(); idle() }
    }

    private fun load() { files = Stickers.list(context); cells.notifyDataSetChanged() }

    private fun idle(message: String? = null) {
        val copy = ime.copiedImage()?.takeIf { it != savedCopy }
        hint.text = message ?: context.getString(if (files.isEmpty()) R.string.keyboard_stickers_empty else R.string.keyboard_stickers_hint)
        second.visibility = GONE
        offer(first, R.string.keyboard_stickers_save_copied.takeIf { copy != null }) {
            first.visibility = GONE // one tap, one save
            ime.saveCopiedImage { saves ->
                savedCopy = copy!!; load(); grid.setSelection(0)
                idle(StickerShareActivity.line(context, saves))
            }
        }
    }

    private fun askRemove(file: File) {
        hint.text = context.getString(R.string.keyboard_stickers_remove_question)
        offer(first, R.string.keyboard_stickers_keep) { idle() }
        offer(second, R.string.macros_remove) { Stickers.remove(context, file); load(); idle() }
    }

    private fun offer(view: TextView, label: Int?, run: () -> Unit) {
        view.visibility = if (label == null) GONE else VISIBLE
        if (label != null) view.text = context.getString(label)
        view.setOnClickListener { press(); run() }
    }

    private fun cell() = ImageView(context).apply {
        layoutParams = android.widget.AbsListView.LayoutParams(LayoutParams.MATCH_PARENT, dp(CELL))
        setPadding(dp(6), dp(6), dp(6), dp(6)); background = pressable()
    }

    private fun bind(view: ImageView, i: Int) {
        val file = files.getOrNull(i - 1)
        view.tag = file
        view.setOnLongClickListener(null)
        if (file == null) {
            view.scaleType = ImageView.ScaleType.CENTER
            view.setImageResource(R.drawable.ic_add); view.setColorFilter(quiet)
            view.contentDescription = context.getString(R.string.stickers_add)
            view.isLongClickable = false
            view.setOnClickListener { press(); ime.openStickerSettings() }
            return
        }
        view.clearColorFilter(); view.scaleType = ImageView.ScaleType.FIT_CENTER
        view.contentDescription = context.getString(R.string.stickers_one, i)
        view.setImageBitmap(Stickers.cachedThumb(file))
        if (view.drawable == null || Stickers.cachedThumb(file) == null) Stickers.work.execute {
            val thumb = Stickers.thumb(file, dp(CELL))
            view.post { if (view.tag == file) view.setImageBitmap(thumb) }
        }
        view.setOnClickListener {
            press()
            ime.sendSticker(file) { sent -> idle(if (sent) null else context.getString(R.string.keyboard_stickers_not_taken)) }
        }
        view.setOnLongClickListener { askRemove(file); true }
    }

    private fun press() = tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
    private fun action() = text(14f, 600, ink).apply {
        gravity = Gravity.CENTER; setPadding(dp(14), 0, dp(14), 0); background = pressable(); visibility = GONE
    }
    private fun text(size: Float, weight: Int, color: Int) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); setTextColor(color); useInter(weight)
    }
    private fun pressable() = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(context.getColor(R.color.pressed)))
        addState(intArrayOf(), ColorDrawable(android.graphics.Color.TRANSPARENT))
    }
    private fun dp(v: Int) = (v * density).roundToInt()

    private companion object {
        const val CELL = 80
        const val LINE = 44
    }
}
