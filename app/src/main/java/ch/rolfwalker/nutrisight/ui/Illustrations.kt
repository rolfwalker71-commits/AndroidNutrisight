package ch.rolfwalker.nutrisight.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPainter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Illustrations of the iOS app (Illustrations.swift). */
enum class IllustrationKind { plate, chart, scale, key, heart, camera, search, water, barcode, text, empty, generated }

/**
 * Hand-built vector illustrations (no image assets, scale freely, light/dark aware) – port of Illustration in
 * Components/Illustrations.swift. Drawn in a 200 × 200 space (like iOS) and scaled to [size].
 */
@Composable
fun Illustration(kind: IllustrationKind, size: Dp = 120.dp, modifier: Modifier = Modifier) {
    val t = Tok
    val heartIcon = rememberVectorPainter(Icons.Filled.Favorite)
    val lockIcon = rememberVectorPainter(Icons.Filled.Lock)
    val p = Palette(t.card, if (t.dark) Color.Black else Color.White, t.label, t.gray, heartIcon, lockIcon)
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 200f
        scale(s, s, pivot = Offset.Zero) {
            when (kind) {
                IllustrationKind.plate, IllustrationKind.empty -> plate(p)
                IllustrationKind.chart -> chart(p)
                IllustrationKind.scale -> scaleArt(p)
                IllustrationKind.key -> key(p)
                IllustrationKind.heart -> heart()
                IllustrationKind.camera -> camera()
                IllustrationKind.search -> search()
                IllustrationKind.water -> water()
                IllustrationKind.barcode -> barcode(p)
                IllustrationKind.text -> textBubble()
                IllustrationKind.generated -> generated()
            }
        }
    }
}

/** Colors and icons that depend on the theme (resolved in composition). */
private class Palette(
    val card: Color, val systemBackground: Color, val primary: Color, val gray: Color,
    val heart: VectorPainter, val lock: VectorPainter,
)

// ---- Shapes -------------------------------------------------------------------------------------------------------

private fun leafPath(r: Rect) = Path().apply {
    val w = r.width; val h = r.height
    moveTo(r.left + w * 0.5f, r.bottom)
    cubicTo(r.left - w * 0.25f, r.top + h * 0.65f, r.left + w * 0.05f, r.top + h * 0.1f, r.left + w * 0.5f, r.top)
    cubicTo(r.right - w * 0.05f, r.top + h * 0.1f, r.right + w * 0.25f, r.top + h * 0.65f, r.left + w * 0.5f, r.bottom)
    close()
}

private fun sparklePath(r: Rect) = Path().apply {
    val c = r.center
    val rad = minOf(r.width, r.height) / 2
    val k = rad * 0.22f
    moveTo(c.x, c.y - rad)
    quadraticTo(c.x + k, c.y - k, c.x + rad, c.y)
    quadraticTo(c.x + k, c.y + k, c.x, c.y + rad)
    quadraticTo(c.x - k, c.y + k, c.x - rad, c.y)
    quadraticTo(c.x - k, c.y - k, c.x, c.y - rad)
    close()
}

private fun dropPath(r: Rect) = Path().apply {
    val w = r.width; val h = r.height
    val midX = r.center.x
    moveTo(midX, r.top)
    cubicTo(midX + w * 0.1f, r.top + h * 0.22f, r.right, r.top + h * 0.36f, r.right, r.top + h * 0.64f)
    val c = Offset(midX, r.top + h * 0.64f)
    arcTo(Rect(c, w / 2), 0f, 180f, false)
    cubicTo(r.left, r.top + h * 0.36f, midX - w * 0.1f, r.top + h * 0.22f, midX, r.top)
    close()
}

/** Classic heart (SF Symbol heart.fill) in [r]. */
private fun heartPath(r: Rect) = Path().apply {
    fun x(v: Float) = r.left + r.width * v / 100f
    fun y(v: Float) = r.top + r.height * v / 92f
    moveTo(x(50f), y(88f))
    cubicTo(x(22f), y(68f), x(2f), y(50f), x(2f), y(30f))
    cubicTo(x(2f), y(14f), x(14f), y(4f), x(28f), y(4f))
    cubicTo(x(38f), y(4f), x(46f), y(10f), x(50f), y(18f))
    cubicTo(x(54f), y(10f), x(62f), y(4f), x(72f), y(4f))
    cubicTo(x(86f), y(4f), x(98f), y(14f), x(98f), y(30f))
    cubicTo(x(98f), y(50f), x(78f), y(68f), x(50f), y(88f))
    close()
}

private fun cornerPath(r: Rect) = Path().apply {
    moveTo(r.left, r.bottom); lineTo(r.left, r.top); lineTo(r.right, r.top)
}

// ---- Drawing helpers (200 × 200 space, offsets from the center like SwiftUI .offset) -----------------------------

private fun frame(w: Float, h: Float, x: Float = 0f, y: Float = 0f) = Rect(Offset(100 + x - w / 2, 100 + y - h / 2), Size(w, h))

/** Top-to-bottom gradient over [r]. */
private fun vg(r: Rect, a: Color, b: Color) = Brush.verticalGradient(listOf(a, b), startY = r.top, endY = r.bottom)

/** Top-leading to bottom-trailing gradient over [r]. */
private fun dg(r: Rect, a: Color, b: Color, c: Color) = Brush.linearGradient(listOf(a, b, c), start = r.topLeft, end = r.bottomRight)

private fun DrawScope.rotated(deg: Float, r: Rect, block: DrawScope.() -> Unit) =
    if (deg == 0f) block() else rotate(deg, pivot = r.center, block = block)

private fun DrawScope.circle(color: Color, d: Float, x: Float = 0f, y: Float = 0f) = drawCircle(color, d / 2, Offset(100 + x, 100 + y))
private fun DrawScope.circle(brush: (Rect) -> Brush, d: Float, x: Float = 0f, y: Float = 0f) {
    val r = frame(d, d, x, y); drawCircle(brush(r), d / 2, r.center)
}

private fun DrawScope.rrect(color: Color, w: Float, h: Float, radius: Float, x: Float = 0f, y: Float = 0f, rot: Float = 0f) {
    val r = frame(w, h, x, y)
    rotated(rot, r) { drawRoundRect(color, r.topLeft, r.size, CornerRadius(radius)) }
}

private fun DrawScope.rrect(brush: (Rect) -> Brush, w: Float, h: Float, radius: Float, x: Float = 0f, y: Float = 0f, rot: Float = 0f) {
    val r = frame(w, h, x, y)
    rotated(rot, r) { drawRoundRect(brush(r), r.topLeft, r.size, CornerRadius(radius)) }
}

private fun DrawScope.capsule(color: Color, w: Float, h: Float, x: Float = 0f, y: Float = 0f, rot: Float = 0f) =
    rrect(color, w, h, minOf(w, h) / 2, x, y, rot)

private fun DrawScope.leaf(color: Color, w: Float, h: Float, x: Float = 0f, y: Float = 0f, rot: Float = 0f) {
    val r = frame(w, h, x, y); rotated(rot, r) { drawPath(leafPath(r), color) }
}

private fun DrawScope.leaf(brush: (Rect) -> Brush, w: Float, h: Float, x: Float = 0f, y: Float = 0f, rot: Float = 0f) {
    val r = frame(w, h, x, y); rotated(rot, r) { drawPath(leafPath(r), brush(r)) }
}

private fun DrawScope.sparkle(color: Color, d: Float, x: Float, y: Float) = drawPath(sparklePath(frame(d, d, x, y)), color)

private fun DrawScope.drop(color: Color, w: Float, h: Float, x: Float = 0f, y: Float = 0f) = drawPath(dropPath(frame(w, h, x, y)), color)

/** Soft drop shadow below a shape (iOS .shadow(radius:y:)). */
private fun DrawScope.softShadow(color: Color, w: Float, h: Float, radius: Float, y: Float, alpha: Float) {
    for (i in 1..4) {
        val grow = i * 2.5f
        drawRoundRect(color.copy(alpha = alpha / 4), frame(w + grow, h + grow, 0f, y).topLeft, Size(w + grow, h + grow), CornerRadius(radius + grow / 2))
    }
}

private fun DrawScope.icon(painter: VectorPainter, sizePx: Float, x: Float, y: Float, tint: Color) {
    val r = frame(sizePx, sizePx, x, y)
    translate(r.left, r.top) { with(painter) { draw(Size(sizePx, sizePx), colorFilter = ColorFilter.tint(tint)) } }
}

private fun rgb(r: Double, g: Double, b: Double) = Color(r.toFloat(), g.toFloat(), b.toFloat())
private fun white(v: Double) = rgb(v, v, v)

// ---- Backdrop -----------------------------------------------------------------------------------------------------

private fun DrawScope.backdrop(tint: Color) {
    circle(tint.copy(alpha = 0.14f), 190f)
    circle(tint.copy(alpha = 0.10f), 60f, 72f, -70f)
    circle(tint.copy(alpha = 0.18f), 26f, -82f, 52f)
    sparkle(tint.copy(alpha = 0.85f), 22f, 74f, 62f)
    sparkle(tint.copy(alpha = 0.55f), 14f, -70f, -68f)
}

// ---- Plate --------------------------------------------------------------------------------------------------------

private fun DrawScope.plate(p: Palette) {
    backdrop(Brand.accent)
    val cutlery = p.gray.copy(alpha = 0.45f)
    capsule(cutlery, 9f, 96f, -78f, 6f)
    for (i in 0 until 3) capsule(cutlery, 3f, 26f, -84f + i * 6f, -52f)
    capsule(cutlery, 12f, 96f, 78f, 6f)
    // plate
    for (i in 1..4) circle(Color.Black.copy(alpha = 0.035f), 128f + i * 3f, 0f, 5f)
    circle({ vg(it, Color.White, white(0.88)) }, 128f)
    drawCircle(white(0.80), 48f, Offset(100f, 100f), style = Stroke(2f))
    // food
    leaf({ vg(it, Brand.accentLight, Brand.accentDeep) }, 34f, 52f, -18f, -12f, -35f)
    leaf(Brand.accent, 26f, 40f, 2f, -22f, 28f)
    circle({ vg(it, rgb(1.0, 0.45, 0.35), rgb(0.9, 0.2, 0.25)) }, 30f, 20f, 12f)
    circle(Color.White.copy(alpha = 0.55f), 8f, 14f, 5f)
    circle({ vg(it, Brand.carbs, rgb(0.95, 0.5, 0.1)) }, 24f, -12f, 24f)
}

// ---- Chart --------------------------------------------------------------------------------------------------------

private fun DrawScope.chart(p: Palette) {
    val heights = listOf(42f, 66f, 54f, 96f)
    backdrop(Brand.areaStats)
    softShadow(Color.Black, 140f, 120f, 24f, 5f, 0.12f)
    rrect(p.card, 140f, 120f, 24f)
    // bars, bottom aligned, HStack spacing 10, offset y 14
    val maxH = heights.max() * 0.85f
    val bottom = 100f + 14f + maxH / 2
    for (i in 0 until 4) {
        val h = heights[i] * 0.85f
        val left = 100f - 55f + i * 30f
        val r = Rect(left, bottom - h, left + 20f, bottom)
        val a = if (i == 3) 1f else 0.55f
        val b = if (i == 3) 0.75f else 0.35f
        drawRoundRect(vg(r, Brand.areaStats.copy(alpha = a), Brand.areaStats.copy(alpha = b)), r.topLeft, r.size, CornerRadius(6f))
    }
    leaf(Brand.accent, 18f, 28f, 40f, -52f, -24f)
    leaf(Brand.accentLight, 14f, 22f, 52f, -50f, 30f)
}

// ---- Scale --------------------------------------------------------------------------------------------------------

private fun DrawScope.scaleArt(p: Palette) {
    val body = Brand.areaBody
    backdrop(body)
    softShadow(body, 130f, 112f, 30f, 6f, 0.35f)
    rrect({ vg(it, body.copy(alpha = 0.85f), body) }, 130f, 112f, 30f)
    rrect(Color.White, 96f, 52f, 18f, 0f, -10f)
    val arc = frame(64f, 64f, 0f, 8f)
    drawArc(body.copy(alpha = 0.25f), 180f, 180f, false, arc.topLeft, arc.size, style = Stroke(8f, cap = StrokeCap.Round))
    drawArc(Brand.accent, 180f, 108f, false, arc.topLeft, arc.size, style = Stroke(8f, cap = StrokeCap.Round))
    // needle, rotated around its bottom
    val needle = frame(3f, 22f, 6f, -6f)
    rotate(24f, pivot = Offset(needle.center.x, needle.bottom)) {
        drawRoundRect(white(0.25), needle.topLeft, needle.size, CornerRadius(1.5f))
    }
    icon(p.heart, 22f, 0f, 32f, Color.White)
    capsule(p.gray.copy(alpha = 0.4f), 24f, 10f, -42f, 62f)
    capsule(p.gray.copy(alpha = 0.4f), 24f, 10f, 42f, 62f)
}

// ---- Key ----------------------------------------------------------------------------------------------------------

private fun DrawScope.key(p: Palette) {
    backdrop(Brand.areaSettings)
    val metal = rgb(0.95, 0.6, 0.15)
    translate(-18f, 6f) {
        rotate(-35f, pivot = Offset(100f, 100f)) {
            circle({ vg(it, Brand.carbs, rgb(0.95, 0.55, 0.1)) }, 74f)
            circle(p.systemBackground, 26f)
            rrect(metal, 84f, 18f, 5f, 62f, 0f)
            rrect(metal, 12f, 22f, 3f, 84f, 14f)
            rrect(metal, 12f, 16f, 3f, 62f, 12f)
        }
    }
    icon(p.lock, 34f, 54f, 58f, Brand.areaSettings)
}

// ---- Heart --------------------------------------------------------------------------------------------------------

private fun DrawScope.heart() {
    val body = Brand.areaBody
    backdrop(body)
    val r = frame(112f, 100f, 0f, 2f)
    for (i in 1..4) drawPath(heartPath(frame(112f + i * 3, 100f + i * 3, 0f, 8f)), body.copy(alpha = 0.06f))
    drawPath(heartPath(r), vg(r, rgb(1.0, 0.45, 0.55), body))
    val ecg = Path().apply {
        moveTo(52f, 106f); lineTo(80f, 106f); lineTo(90f, 84f); lineTo(104f, 128f); lineTo(114f, 100f); lineTo(148f, 100f)
    }
    drawPath(ecg, Color.White, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    leaf(Brand.accent, 22f, 34f, 54f, -50f, 35f)
}

// ---- Camera -------------------------------------------------------------------------------------------------------

private fun DrawScope.camera() {
    backdrop(Brand.accent)
    softShadow(Brand.accentDeep, 140f, 104f, 26f, 6f, 0.35f)
    rrect({ dg(it, Brand.accentLight, Brand.accent, Brand.accentDeep) }, 140f, 104f, 26f)
    rrect(Brand.accentDeep, 38f, 14f, 8f, -34f, -58f)
    circle(Color.White, 66f)
    circle({ vg(it, rgb(0.12, 0.2, 0.3), rgb(0.05, 0.1, 0.18)) }, 50f)
    circle(Brand.water.copy(alpha = 0.5f), 22f)
    circle(Color.White.copy(alpha = 0.8f), 9f, -9f, -10f)
    circle(Color.White.copy(alpha = 0.9f), 9f, 48f, -32f)
    circle(Brand.fat, 26f, -76f, -48f)
    leaf(Brand.accentLight, 18f, 28f, 76f, 56f, -20f)
}

// ---- Search -------------------------------------------------------------------------------------------------------

private fun DrawScope.search() {
    backdrop(Brand.carbs)
    // carrot
    translate(-22f, 12f) {
        rotate(30f, pivot = Offset(100f, 100f)) {
            val r = frame(34f, 96f)
            drawRoundRect(vg(r, rgb(1.0, 0.62, 0.2), rgb(0.95, 0.42, 0.1)), r.topLeft, r.size, CornerRadius(17f))
            leaf(Brand.accent, 14f, 30f, -8f, -62f, -25f)
            leaf(Brand.accentLight, 14f, 34f, 0f, -66f)
            leaf(Brand.accent, 14f, 30f, 8f, -62f, 25f)
        }
    }
    // magnifier
    circle(Color.White.copy(alpha = 0.35f), 74f, 20f, -14f)
    drawCircle(Brand.areaSettings, 37f, Offset(120f, 86f), style = Stroke(10f))
    capsule(Brand.areaSettings, 12f, 40f, 66f, 36f, -45f)
}

// ---- Water --------------------------------------------------------------------------------------------------------

private fun DrawScope.water() {
    backdrop(Brand.water)
    for (i in 1..4) drop(Brand.water.copy(alpha = 0.06f), 84f + i * 3, 112f + i * 3, 0f, 6f)
    val r = frame(84f, 112f)
    drawPath(dropPath(r), vg(r, rgb(0.55, 0.85, 1.0), Brand.water))
    capsule(Color.White.copy(alpha = 0.7f), 8f, 30f, -18f, 14f, 15f)
    drop(Brand.water.copy(alpha = 0.7f), 28f, 38f, 62f, 36f)
    drop(Brand.water.copy(alpha = 0.5f), 20f, 26f, -64f, -30f)
}

// ---- Barcode ------------------------------------------------------------------------------------------------------

private fun DrawScope.barcode(p: Palette) {
    backdrop(Brand.carbs)
    softShadow(Color.Black, 138f, 100f, 22f, 5f, 0.12f)
    rrect(p.card, 138f, 100f, 22f)
    val widths = listOf(3, 1, 2, 1, 4, 1, 2, 3, 1, 2)
    val total = widths.sumOf { it * 2.4 }.toFloat() + (widths.size - 1) * 4f
    var x = 100f - total / 2
    for (w in widths) {
        val bw = w * 2.4f
        drawRect(p.primary.copy(alpha = 0.85f), Offset(x, 100f - 27f), Size(bw, 54f))
        x += bw + 4f
    }
    // scan line with glow
    rrect(Brand.fat.copy(alpha = 0.25f), 154f, 9f, 4.5f)
    rrect(Brand.fat, 150f, 3f, 0f)
    for (i in 0 until 4) {
        val cx = if (i == 0 || i == 3) -74f else 74f
        val cy = if (i < 2) -56f else 56f
        val r = frame(22f, 22f, cx, cy)
        rotate(i * 90f, pivot = r.center) {
            drawPath(cornerPath(r), Brand.accent, style = Stroke(5f, cap = StrokeCap.Round))
        }
    }
}

// ---- Image generation ---------------------------------------------------------------------------------------------

private fun DrawScope.generated() {
    backdrop(Brand.areaStats)
    rotate(-6f, pivot = Offset(100f, 100f)) {
        softShadow(Brand.areaStats, 128f, 128f, 26f, 6f, 0.35f)
        rrect({ dg(it, rgb(0.62, 0.45, 1.0), rgb(1.0, 0.45, 0.62), rgb(1.0, 0.72, 0.35)) }, 128f, 128f, 26f)
        rrect(Color.White.copy(alpha = 0.92f), 106f, 106f, 18f)
        circle(white(0.93), 70f)
    }
    leaf(Brand.accent, 22f, 36f, -8f, -4f, -30f)
    circle(Brand.fat, 20f, 10f, 10f)
    sparkle(Color.White, 34f, 54f, -54f)
    sparkle(rgb(1.0, 0.85, 0.4), 20f, -62f, 40f)
}

// ---- Text ---------------------------------------------------------------------------------------------------------

private fun DrawScope.textBubble() {
    val fat = Brand.fat
    backdrop(fat)
    softShadow(fat, 140f, 98f, 26f, 6f, 0.35f)
    rrect({ vg(it, fat.copy(alpha = 0.85f), fat) }, 140f, 98f, 26f)
    drawPath(Path().apply { moveTo(78f, 140f); lineTo(70f, 166f); lineTo(104f, 142f); close() }, fat)
    val widths = listOf(90f, 70f, 52f)
    val alphas = listOf(1f, 0.85f, 0.7f)
    for (i in 0 until 3) {
        drawRoundRect(Color.White.copy(alpha = alphas[i]), Offset(53f, 75f + i * 17f), Size(widths[i], 8f), CornerRadius(4f))
    }
    leaf(Brand.accent, 20f, 32f, 58f, -50f, 30f)
}

// ---- Empty state, icon badge --------------------------------------------------------------------------------------

/** Empty state with illustration, title, text and optional action (EmptyStateView). */
@Composable
fun EmptyStateView(
    kind: IllustrationKind,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    size: Dp = 150.dp,
    actionTitle: String? = null,
    action: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Illustration(kind, size)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Tok.secondary, textAlign = TextAlign.Center)
        if (actionTitle != null && action != null) {
            Button(action, colors = ButtonDefaults.buttonColors(containerColor = Brand.accent), modifier = Modifier.padding(top = 4.dp)) {
                Text(actionTitle, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Colored symbol tile for lists (settings and others) – IconBadge. */
@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 30.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.55f))
    }
}
