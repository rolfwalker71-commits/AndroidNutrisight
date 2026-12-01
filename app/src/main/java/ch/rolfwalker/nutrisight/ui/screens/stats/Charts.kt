package ch.rolfwalker.nutrisight.ui.screens.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.ui.Tok
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Simple Canvas charts replacing Swift Charts (BarMark, LineMark/PointMark, RuleMark, SectorMark).

/** One bar of a [BarChart]. [label] is drawn under the bar when not null. */
data class BarPoint(val value: Double, val color: Color, val alpha: Float = 1f, val label: String? = null)

/** "Nice" axis ticks between [lo] and [hi] (about [count] steps). */
internal fun niceTicks(lo: Double, hi: Double, count: Int = 4): List<Double> {
    if (hi <= lo) return listOf(lo)
    val raw = (hi - lo) / count
    val mag = 10.0.pow(floor(log10(raw)))
    val norm = raw / mag
    val step = mag * when {
        norm <= 1 -> 1.0
        norm <= 2 -> 2.0
        norm <= 2.5 -> 2.5
        norm <= 5 -> 5.0
        else -> 10.0
    }
    val first = ceil(lo / step - 1e-9) * step
    val out = ArrayList<Double>()
    var v = first
    while (v <= hi + step * 1e-6) { out += v; v += step }
    return out
}

private fun tickText(v: Double, step: Double) = v.fmt(if (step < 1) 1 else 0)

/** SwiftUI `.gradient`: slightly lighter at the top. */
private fun gradientOf(c: Color) = Brush.verticalGradient(listOf(lerp(c, Color.White, 0.18f), c))

private fun DrawScope.dashedLine(color: Color, y: Float, x0: Float, x1: Float, width: Float = 1.dp.toPx(), dash: FloatArray = floatArrayOf(4.dp.toPx(), 4.dp.toPx())) =
    drawLine(color, Offset(x0, y), Offset(x1, y), strokeWidth = width, pathEffect = PathEffect.dashPathEffect(dash))

/** Y axis labels on the trailing side plus light grid lines; returns the plot width. */
private fun DrawScope.yAxis(tm: TextMeasurer, ticks: List<Double>, toY: (Double) -> Float, labelColor: Color, gridColor: Color, style: TextStyle): Float {
    val step = if (ticks.size > 1) ticks[1] - ticks[0] else 1.0
    val labels = ticks.map { tm.measure(tickText(it, step), style) }
    val labelW = (labels.maxOfOrNull { it.size.width } ?: 0) + 6.dp.toPx()
    val plotW = size.width - labelW
    ticks.forEachIndexed { i, t ->
        val y = toY(t)
        drawLine(gridColor, Offset(0f, y), Offset(plotW, y), strokeWidth = 0.5.dp.toPx())
        val l = labels[i]
        drawText(l, labelColor, Offset(plotW + 6.dp.toPx(), (y - l.size.height / 2f).coerceIn(0f, size.height - l.size.height)))
    }
    return plotW
}

/**
 * Bar chart with a dashed goal line (RuleMark) and optional annotation above its trailing end.
 * Bars with [BarPoint.alpha] < 1 are the "not logged" days.
 */
@Composable
fun BarChart(bars: List<BarPoint>, rule: Double?, modifier: Modifier = Modifier, ruleLabel: String? = null, height: Dp = 200.dp, corner: Dp = 4.dp) {
    val tm = rememberTextMeasurer()
    val labelColor = Tok.secondary
    val gridColor = Tok.separator.copy(alpha = 0.5f)
    val style = TextStyle(fontSize = 10.sp, color = labelColor)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val xLabelH = tm.measure("0", style).size.height + 4.dp.toPx()
        val annH = if (ruleLabel != null) tm.measure(ruleLabel, style).size.height + 2.dp.toPx() else 0f
        val top = annH
        val bottom = size.height - xLabelH
        val maxV = max(bars.maxOfOrNull { it.value } ?: 0.0, rule ?: 0.0).let { if (it <= 0) 1.0 else it }
        val ticks = niceTicks(0.0, maxV)
        val hi = max(ticks.last(), maxV)
        fun toY(v: Double) = (bottom - (v / hi) * (bottom - top)).toFloat()
        val plotW = yAxis(tm, ticks, ::toY, labelColor, gridColor, style)

        if (bars.isNotEmpty()) {
            val slot = plotW / bars.size
            val barW = max(1f, slot * if (bars.size <= 10) 0.6f else 0.72f)
            val r = min(corner.toPx(), barW / 2)
            bars.forEachIndexed { i, b ->
                val cx = slot * i + slot / 2
                if (b.value > 0) {
                    val y = toY(b.value)
                    val h = bottom - y
                    drawRoundRect(gradientOf(b.color), Offset(cx - barW / 2, y), Size(barW, h), CornerRadius(min(r, h / 2)), alpha = b.alpha)
                }
                b.label?.let { text ->
                    val l = tm.measure(text, style)
                    val x = (cx - l.size.width / 2f).coerceIn(0f, size.width - l.size.width)
                    drawText(l, labelColor, Offset(x, bottom + 4.dp.toPx()))
                }
            }
        }
        if (rule != null && rule > 0) {
            val y = toY(rule)
            dashedLine(labelColor, y, 0f, plotW)
            if (ruleLabel != null) {
                val l = tm.measure(ruleLabel, style)
                drawText(l, labelColor, Offset(plotW - l.size.width, y - l.size.height - 2.dp.toPx()))
            }
        }
    }
}

/**
 * Line chart over time (LineMark with catmull-rom interpolation and PointMarks), Y domain not including zero,
 * optional dashed rule (e.g. target weight) that also extends the domain.
 */
@Composable
fun LineChart(points: List<Pair<Long, Double>>, color: Color, modifier: Modifier = Modifier, rule: Double? = null, ruleColor: Color = color, height: Dp = 180.dp, pointRadius: Dp = 2.8.dp) {
    val tm = rememberTextMeasurer()
    val labelColor = Tok.secondary
    val gridColor = Tok.separator.copy(alpha = 0.5f)
    val style = TextStyle(fontSize = 10.sp, color = labelColor)
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (points.isEmpty()) return@Canvas
        val sorted = points.sortedBy { it.first }
        val xLabelH = tm.measure("0", style).size.height + 4.dp.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - xLabelH
        var lo = sorted.minOf { it.second }
        var hi = sorted.maxOf { it.second }
        if (rule != null) { lo = min(lo, rule); hi = max(hi, rule) }
        if (hi - lo < 0.5) { lo -= 0.5; hi += 0.5 }
        val pad = (hi - lo) * 0.08
        val ticks = niceTicks(lo - pad, hi + pad)
        val yLo = min(ticks.first(), lo - pad)
        val yHi = max(ticks.last(), hi + pad)
        fun toY(v: Double) = (bottom - (v - yLo) / (yHi - yLo) * (bottom - top)).toFloat()
        val plotW = yAxis(tm, ticks, ::toY, labelColor, gridColor, style)
        val inset = 8.dp.toPx()
        val t0 = sorted.first().first
        val t1 = sorted.last().first
        val span = max(1L, t1 - t0).toDouble()
        fun toX(t: Long) = (inset + (t - t0) / span * (plotW - 2 * inset)).toFloat()

        // X labels: about 4 dates
        val days = Days.of(t0).let { a -> java.time.temporal.ChronoUnit.DAYS.between(a, Days.of(t1)) }
        val n = min(3, days.toInt())
        val ticksX = if (n <= 0) listOf(t0) else (0..n).map { t0 + (t1 - t0) * it / n }
        for (t in ticksX) {
            val l = tm.measure(Fmt.dayMonth(t), style)
            val x = (toX(t) - l.size.width / 2f).coerceIn(0f, max(0f, plotW - l.size.width))
            drawText(l, labelColor, Offset(x, bottom + 4.dp.toPx()))
        }

        if (rule != null) dashedLine(ruleColor, toY(rule), 0f, plotW, dash = floatArrayOf(5.dp.toPx(), 4.dp.toPx()))

        val pts = sorted.map { Offset(toX(it.first), toY(it.second)) }
        if (pts.size >= 2) {
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 0 until pts.size - 1) {
                    val p0 = pts[max(0, i - 1)]
                    val p1 = pts[i]
                    val p2 = pts[i + 1]
                    val p3 = pts[min(pts.size - 1, i + 2)]
                    val c1 = Offset(p1.x + (p2.x - p0.x) / 6, p1.y + (p2.y - p0.y) / 6)
                    val c2 = Offset(p2.x - (p3.x - p1.x) / 6, p2.y - (p3.y - p1.y) / 6)
                    cubicTo(c1.x, c1.y, c2.x, c2.y, p2.x, p2.y)
                }
            }
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        pts.forEach { drawCircle(color, pointRadius.toPx(), it) }
    }
}

/** Donut (SectorMark with innerRadius ratio and angular inset). */
@Composable
fun Donut(values: List<Pair<Double, Color>>, modifier: Modifier = Modifier, innerRatio: Float = 0.62f, insetDegrees: Float = 2f) {
    val track = Tok.label.copy(alpha = 0.08f)
    Canvas(modifier) {
        val total = values.sumOf { max(0.0, it.first) }
        val outer = size.minDimension / 2
        val w = outer * (1 - innerRatio)
        val r = outer - w / 2
        val tl = Offset(center.x - r, center.y - r)
        val sz = Size(2 * r, 2 * r)
        if (total <= 0) {
            drawArc(track, 0f, 360f, false, tl, sz, style = Stroke(w))
            return@Canvas
        }
        val nonZero = values.count { it.first > 0 }
        var start = -90f
        for ((v, c) in values) {
            if (v <= 0) continue
            val sweep = (v / total * 360).toFloat()
            val gap = if (nonZero > 1) min(insetDegrees, sweep / 2) else 0f
            drawArc(c, start + gap / 2, sweep - gap, false, tl, sz, style = Stroke(w))
            start += sweep
        }
    }
}

