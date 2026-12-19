package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import ly.anoma.hex.R
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.log10

/** Labs › Keyboard › Voice bars across the keyboard: while Hex records, the keys' place is the recording bar's dot
 * screen ([DotScopeView]'s dots, 5 dp apart) grown to the whole keyboard. Bars of dots, tallest in the middle, jump up
 * with the voice's level and settle back between words, each capped with a bright dot; light wells up from the bottom
 * and the faint grid brightens as the voice gets louder. Only the level is known, not its pitches, so the bars are the
 * level shaped into a hill with a little jitter of their own. */
internal class DotBarsView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val step = (5 * density).roundToInt().coerceAtLeast(3)
    private val ink = context.getColor(R.color.ink)
    private val dim = tile(.95f * density)
    private val bright = tile(1.1f * density)
    private val grid = Paint().apply { shader = dim }
    private val body = Paint().apply { shader = bright }
    private val tip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    private val light = Paint()
    private val shift = Matrix()
    private var targets = FloatArray(0)
    private var heights = FloatArray(0)
    /** When the last frame was drawn, so the bars ease at the same speed whatever the frame rate. */
    private var lastFrame = 0L
    private var loud = 0f
    private val random = java.util.Random()

    /** One cell of the dot grid: an ink dot of [radius] in a [step]-square tile, so a rectangle drawn with it is dots. */
    private fun tile(radius: Float): BitmapShader {
        val bitmap = Bitmap.createBitmap(step, step, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawCircle(step / 2f, step / 2f, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink })
        return BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    fun clear() { targets.fill(0f); heights.fill(0f); loud = 0f; lastFrame = 0L; invalidate() }

    /** The voice's level, as [DotScopeView.push] takes it. */
    fun push(rms: Float) {
        // In decibels, as a meter reads: the room's hush (about -60 dB) is flat, soft speech already shows, and normal
        // speech into a phone's microphone (about -40 dB) stands three-quarters tall.
        val level = ((20 * log10(rms.coerceAtLeast(1e-6f)) - QUIET_DB) / (LOUD_DB - QUIET_DB)).coerceIn(0f, 1f)
        val n = targets.size
        for (i in 0 until n) {
            val c = if (n > 1) (i - (n - 1) / 2f) / ((n - 1) / 2f) else 0f
            targets[i] = (level * exp(-c * c * 2.2f) * (.75f + .5f * (random.nextFloat() * 2 - 1))).coerceIn(0f, 1f)
        }
        postInvalidateOnAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // A bar is three dots wide with one dot's gap; the bars sit centred on the grid.
        val count = max(1, (w / step + 1) / 4)
        targets = FloatArray(count); heights = FloatArray(count)
        // The grid lines up with the bottom edge, where the bars stand.
        shift.setTranslate(0f, (h % step).toFloat())
        dim.setLocalMatrix(shift); bright.setLocalMatrix(shift)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        // Bars ease toward their level, up quickly and back down slowly, as a meter's do, timed by the clock rather
        // than by frames.
        val now = android.os.SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 16f else (now - lastFrame).coerceIn(1, 100).toFloat()
        lastFrame = now
        val rise = 1f - exp(-dt / RISE_MS)
        val fall = 1f - exp(-dt / FALL_MS)
        var moving = false
        var sum = 0f
        for (i in heights.indices) {
            val next = heights[i] + (targets[i] - heights[i]) * (if (targets[i] > heights[i]) rise else fall)
            if (kotlin.math.abs(next - heights[i]) > .002f) moving = true
            heights[i] = next; sum += next
        }
        loud = (sum / max(1, heights.size) * 2.2f).coerceIn(0f, 1f)

        // Light from the bottom, taller and brighter with the voice.
        val top = h * (1f - (.3f + .55f * loud))
        light.shader = LinearGradient(0f, h, 0f, top, alpha(ink, (.10f + .22f * loud)), alpha(ink, 0f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, top, w, h, light)

        grid.alpha = (26 * (.6f + .9f * loud)).toInt().coerceAtMost(255)
        canvas.drawRect(0f, 0f, w, h, grid)

        val rows = (h / step).toInt()
        val cells = (width / step)
        val left = ((cells - (heights.size * 4 - 1)) / 2) * step
        for (i in heights.indices) {
            // The height in rows, fractional: the tip glides between rows and the row it is crossing fades in, so the
            // bar grows smoothly rather than a row at a time.
            val tall = (heights[i] * (rows - 2)).coerceAtLeast(0f) + 1f
            val full = tall.toInt() - 1
            val x = (left + i * 4 * step).toFloat()
            for (r in 0..full) {
                val part = if (r < full) 1f else tall - 1f - full
                if (part <= 0f) break
                // Dimmer near the bottom, as in the recording bar's fade.
                body.alpha = (255 * (.3f + .7f * r / max(1f, tall - 1f)) * part).toInt()
                val y = h - (r + 1) * step
                canvas.drawRect(x, y, x + 3 * step, y + step, body)
            }
            val cy = h - (tall - .5f) * step
            for (d in 0 until 3) {
                val cx = x + (d + .5f) * step
                halo.alpha = (40 + 50 * loud).toInt()
                canvas.drawCircle(cx, cy, 2.6f * density, halo)
                canvas.drawCircle(cx, cy, 1.3f * density, tip)
            }
        }
        if (moving) postInvalidateOnAnimation()
    }

    private companion object {
        /** How quickly a bar rises to a louder level and falls back from a quieter one: the time to cover most
         * (63%) of the way, in ms. */
        const val RISE_MS = 45f
        const val FALL_MS = 200f
        /** The levels the bars run between, in dB of full scale: flat at [QUIET_DB] and below, full height at [LOUD_DB]. */
        const val QUIET_DB = -60f
        const val LOUD_DB = -34f
    }

    private fun alpha(color: Int, a: Float) = (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
}
