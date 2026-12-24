package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import android.os.SystemClock
import android.view.View
import androidx.annotation.RequiresApi

/** Labs › Keyboard › Typing heat: a fire behind the keys, seen in the gaps and beside them, fed by typing. The flames are
 * worked out on the GPU ([FIRE], Android 13's runtime shaders); this thread only sets three numbers a frame, and a key only
 * notes its time. Frames stop once the fire is out. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class HeatFireView(context: Context, private val heat: TypingHeat) : View(context) {
    private val shader = RuntimeShader(FIRE)
    private val paint = Paint().also { it.shader = shader }
    private val density = resources.displayMetrics.density
    private var burning = false
    private var last = 0L
    // How far the flames have risen, in the shader's units: a hotter fire also rises faster, without a jump.
    private var risen = 0f
    private val frame = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            // 60 frames a second is smooth for fire; a 120 Hz screen needn't work for twice that.
            if (now - last >= FRAME_MS) {
                burning = heat.advance(now)
                risen += (now - last).coerceAtMost(100) / 1000f * (1.65f + 1.35f * heat.heat.toFloat())
                last = now
                invalidate()
            }
            if (burning) postOnAnimation(this)
        }
    }
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun key(count: Int) {
        val now = SystemClock.uptimeMillis()
        heat.key(now, count)
        if (burning || !heat.lit || !isShown) return
        // The noise repeats nowhere near here, and small numbers keep its precision.
        burning = true; last = now; risen %= 512f
        postOnAnimation(frame)
    }
    private fun stop() { removeCallbacks(frame); burning = false }

    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); if (!isVisible) stop() }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val size = heat.heat.toFloat()
        if (!burning || size <= 0f) return
        val tall = height * size * TALLEST
        shader.setFloatUniform("bottom", height.toFloat())
        shader.setFloatUniform("tall", tall)
        shader.setFloatUniform("unit", UNIT_DP * density)
        shader.setFloatUniform("cell", CELL_DP * density)
        shader.setFloatUniform("risen", risen)
        shader.setFloatUniform("strength", (size * 6f).coerceAtMost(1f))
        // Nothing burns above the tallest tongue, so nothing is worked out there.
        canvas.drawRect(0f, (height - tall * 2f).coerceAtLeast(0f), width.toFloat(), height.toFloat(), paint)
    }

    private companion object {
        const val FRAME_MS = 14L
        /** The flames' body at its tallest, as a share of the keys' height; the tallest tongues reach about twice that. */
        const val TALLEST = 0.8f
        /** About how wide a tongue of flame is. */
        const val UNIT_DP = 34f
        /** The fire is drawn in square cells this big, in keeping with the dictation bar's dots. */
        const val CELL_DP = 3f

        /** Layers of noise rise through a body that thins with height, so its edge breaks into tongues that sway, narrow and
         * come loose. The colour is the heat left at each point: pale yellow at the root, then yellow, orange and red. */
        const val FIRE = """
uniform float bottom;
uniform float tall;
uniform float unit;
uniform float cell;
uniform float risen;
uniform float strength;

float hash(float2 p) {
    float3 q = fract(float3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float noise(float2 p) {
    float2 i = floor(p);
    float2 f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1, 0)), f.x),
               mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y);
}
half4 main(float2 pixel) {
    // One answer for the whole cell, counted from the bottom edge.
    float2 at = (floor(float2(pixel.x, bottom - pixel.y) / cell) + 0.5) * cell;
    float up = at.y;
    at.y = bottom - up;
    float y = up / tall;
    float2 p = float2(at.x, up) / unit;
    // Tongues sway more the higher they are.
    float sway = noise(float2(p.x * 0.7 + 40.0, p.y * 0.8 - risen * 0.9)) - 0.5;
    p.x += sway * (0.25 + 0.9 * min(y, 1.0));
    // Stretched upwards, and the finer the layer the faster it rises.
    float n = noise(float2(p.x * 1.4, p.y * 0.34 - risen * 1.3)) * 0.55
            + noise(float2(p.x * 2.9 + 17.0, p.y * 0.75 - risen * 2.3)) * 0.29
            + noise(float2(p.x * 6.0 + 5.0, p.y * 1.7 - risen * 3.9)) * 0.16;
    // Each tongue has its own height, most low and a few licking far above the rest, and they take turns.
    float lick = noise(float2(p.x * 0.95 + 90.0, p.y * 0.12 - risen * 0.75));
    float body = 0.38 + 1.15 * lick * lick;
    float left = 1.0 - y / body + (n - 0.5) * 1.9 * smoothstep(0.0, 0.4, y);
    float a = smoothstep(0.02, 0.3, left) * strength;
    // The tallest tips thin out before the drawing, or the keys' top row, ends.
    a *= (1.0 - smoothstep(1.4, 1.95, y)) * smoothstep(0.0, unit, at.y);
    // A few steps of colour and of edge rather than a blur.
    a = floor(a * 4.0 + 0.5) / 4.0;
    left = floor(left * 10.0 + 0.5) / 10.0;
    if (a <= 0.0) return half4(0);
    float3 c = mix(float3(0.70, 0.07, 0.01), float3(0.98, 0.36, 0.03), smoothstep(0.05, 0.42, left));
    c = mix(c, float3(1.0, 0.72, 0.14), smoothstep(0.42, 0.85, left));
    c = mix(c, float3(1.0, 0.92, 0.58), smoothstep(0.88, 1.25, left));
    return half4(half3(c * a), half(a));
}
"""
    }
}
