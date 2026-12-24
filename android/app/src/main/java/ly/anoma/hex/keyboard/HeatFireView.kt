package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View

/** Labs › Keyboard › Typing heat: a fire of square cells behind the keys, seen in the gaps and beside them, fed by typing.
 * Each cell burns a little less than the one under it, as in the old demo-scene fire. A key only notes its time; the fire
 * moves on its own ticks, which stop once it is out. */
internal class HeatFireView(context: Context, private val heat: TypingHeat) : View(context) {
    private val cell = CELL_DP * resources.displayMetrics.density
    private var columns = 0
    private var rows = 0
    // Rows from the top; the last is the coals typing feeds.
    private var burning = FloatArray(0)
    private var pixels = IntArray(0)
    private var picture: Bitmap? = null
    private val square = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val place = RectF()
    private val random = java.util.Random()
    private var ticking = false
    private val tick = object : Runnable {
        override fun run() {
            val fed = heat.advance(SystemClock.uptimeMillis())
            ticking = burn() || fed
            invalidate()
            if (ticking) postDelayed(this, TICK_MS)
        }
    }
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun key(count: Int) {
        heat.key(SystemClock.uptimeMillis(), count)
        if (!ticking && isShown) { ticking = true; postDelayed(tick, TICK_MS) }
    }

    /** One step of the fire; whether any of it still burns. */
    private fun burn(): Boolean {
        val image = picture ?: return false
        val coals = (heat.height * 2.5).coerceAtMost(1.0).toFloat()
        // How far up the keyboard the flames reach: a flicker at first, all the way once red hot.
        val reach = rows * (LOW + (HIGH - LOW) * heat.heat.toFloat())
        val lose = 2f / reach
        for (y in 0 until rows - 1) for (x in 0 until columns) {
            // From the cell below, or beside that one, so the flames lick sideways.
            val from = (x + random.nextInt(3) - 1).coerceIn(0, columns - 1)
            burning[y * columns + x] = (burning[(y + 1) * columns + from] - random.nextFloat() * lose).coerceAtLeast(0f)
        }
        val color = TypingHeat.color(heat.heat) and 0xFFFFFF
        var alight = false
        for (x in 0 until columns) burning[(rows - 1) * columns + x] = coals * (.7f + .3f * random.nextFloat())
        for (i in burning.indices) {
            val b = burning[i]
            if (b > OUT) alight = true
            // In a few steps rather than smoothly: it is a digital fire.
            val alpha = if (b > OUT) ((b * SHADES).toInt() + 1) * (STRONGEST / (SHADES + 1)) else 0
            pixels[i] = (alpha shl 24) or color
        }
        image.setPixels(pixels, 0, columns, 0, 0, columns, rows)
        return alight
    }
    private fun stop() { removeCallbacks(tick); ticking = false; burning.fill(0f) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Every layout of the keyboard (each new suggestion) sizes this to nothing and back: the fire burns on.
        if (w == 0 || h == 0) return
        val across = (w / cell).toInt() + 1; val up = (h / cell).toInt() + 1
        if (across == columns && up == rows) return
        columns = across; rows = up
        burning = FloatArray(columns * rows); pixels = IntArray(columns * rows)
        picture = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888)
    }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); if (!isVisible) stop() }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val image = picture ?: return
        if (!ticking) return
        place.set(0f, height - rows * cell, columns * cell, height.toFloat())
        canvas.drawBitmap(image, null, place, square)
    }

    private companion object {
        const val CELL_DP = 5f
        const val TICK_MS = 50L
        /** The share of the keys' height the flames reach, cold and red hot. */
        const val LOW = 0.2f
        const val HIGH = 1.3f
        const val OUT = 0.04f
        const val SHADES = 6
        const val STRONGEST = 235
    }
}
