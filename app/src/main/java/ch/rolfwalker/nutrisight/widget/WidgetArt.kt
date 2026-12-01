package ch.rolfwalker.nutrisight.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import ch.rolfwalker.nutrisight.ui.Brand

/*
 * Rings and bars as bitmaps for widgets (CalorieRing, MiniBar, Gauge, week bars of the iOS widgets).
 * RemoteViews can't draw arcs or capsules, so they are drawn here; identical images share one bitmap.
 */
internal object WidgetArt {
    private val cache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /** Neutral track that works on light and dark backgrounds (Color.primary.opacity(0.10) on iOS). */
    val track = Color(0x2E8E8E93)

    fun clear() = cache.evictAll()

    /** Pixels per dp for widget bitmaps (capped to keep RemoteViews small). */
    private fun scale(ctx: Context) = ctx.resources.displayMetrics.density.coerceAtMost(2.5f)

    private fun cached(key: String, w: Int, h: Int, draw: (Canvas) -> Unit): Bitmap {
        cache.get(key)?.let { return it }
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(2), h.coerceAtLeast(2), Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp))
        cache.put(key, bmp)
        return bmp
    }

    /**
     * CalorieRing: track plus progress arc (round caps, starting at 12 o'clock). Without [tint] the brand gradient is used,
     * above 100 % the "over" color. [trackColor] lets the lock screen use a white track.
     */
    fun ring(ctx: Context, progress: Double, sizeDp: Float, lineDp: Float, tint: Color? = null, trackColor: Color = track, overColor: Boolean = true): Bitmap {
        val s = scale(ctx)
        val px = (sizeDp * s).toInt().coerceIn(8, 900)
        val p = progress.coerceIn(0.0, 1.0)
        val over = overColor && progress > 1
        val key = "ring|$px|${(p * 1000).toInt()}|$lineDp|${tint?.toArgb()}|${trackColor.toArgb()}|$over"
        return cached(key, px, px) { c ->
            val stroke = lineDp * s
            val r = RectF(stroke / 2, stroke / 2, px - stroke / 2, px - stroke / 2)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                color = trackColor.toArgb()
            }
            c.drawOval(r, paint)
            if (p > 0.002) {
                when {
                    over -> paint.color = Brand.over.toArgb()
                    tint != null -> paint.color = tint.toArgb()
                    else -> {
                        // Theme.ringGradient: accent 75 % → accent → accentDeep, rotated to start at the top.
                        val g = SweepGradient(px / 2f, px / 2f,
                            intArrayOf(Brand.accent.copy(alpha = 0.75f).toArgb(), Brand.accent.toArgb(), Brand.accentDeep.toArgb()),
                            floatArrayOf(0f, 0.5f, 1f))
                        g.setLocalMatrix(Matrix().apply { setRotate(-90f, px / 2f, px / 2f) })
                        paint.shader = g
                    }
                }
                c.drawArc(r, -90f, (360 * p).toFloat(), false, paint)
            }
        }
    }

    /** MiniBar / accessoryLinear gauge: capsule track with a filled capsule. */
    fun bar(ctx: Context, value: Double, goal: Double, fillColor: Color, wDp: Float, hDp: Float, trackColor: Color = track, overColor: Boolean = true): Bitmap {
        val s = scale(ctx)
        val w = (wDp * s).toInt().coerceIn(8, 1400)
        val h = (hDp * s).toInt().coerceIn(2, 100)
        val fraction = if (goal > 0) (value / goal).coerceIn(0.0, 1.0) else 0.0
        val fill = if (overColor && goal > 0 && value > goal * 1.0001) Brand.over else fillColor
        val key = "bar|$w|$h|${(fraction * 1000).toInt()}|${value > 0}|${fill.toArgb()}|${trackColor.toArgb()}"
        return cached(key, w, h) { c ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = trackColor.toArgb() }
            c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), h / 2f, h / 2f, paint)
            val fw = maxOf(w * fraction.toFloat(), if (value > 0) h.toFloat() else 0f)
            if (fw > 0) {
                paint.color = fill.toArgb()
                c.drawRoundRect(RectF(0f, 0f, fw, h.toFloat()), h / 2f, h / 2f, paint)
            }
        }
    }

    /**
     * Week bars of the large widget: one rounded bar per day (over 110 % of the goal red, empty days faint),
     * height relative to max(week, budget).
     */
    fun weekBars(ctx: Context, kcal: List<Double>, goal: Double, budget: Double, wDp: Float, hDp: Float, spacingDp: Float): Bitmap {
        val s = scale(ctx)
        val w = (wDp * s).toInt().coerceIn(8, 1400)
        val h = (hDp * s).toInt().coerceIn(4, 400)
        val key = "week|$w|$h|${kcal.joinToString(",") { it.toInt().toString() }}|${goal.toInt()}|${budget.toInt()}"
        return cached(key, w, h) { c ->
            val n = kcal.size.coerceAtLeast(1)
            val gap = spacingDp * s
            val bw = (w - gap * (n - 1)) / n
            val maxValue = maxOf(kcal.maxOrNull() ?: 1.0, budget, 1.0)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            kcal.forEachIndexed { i, v ->
                val bh = maxOf(4 * s, (h * v / maxValue).toFloat())
                val barColor = if (v > goal * 1.1) Brand.over else Brand.accent
                paint.color = barColor.copy(alpha = if (v > 0) 1f else 0.2f).toArgb()
                val x = i * (bw + gap)
                c.drawRoundRect(RectF(x, h - bh, x + bw, h.toFloat()), 3 * s, 3 * s, paint)
            }
        }
    }
}
