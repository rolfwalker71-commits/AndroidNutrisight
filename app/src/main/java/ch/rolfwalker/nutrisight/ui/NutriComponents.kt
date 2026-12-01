package ch.rolfwalker.nutrisight.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.fmt
import java.time.LocalDate

// Shared building blocks of the iOS Components.swift / Theme.swift.

/** Card like the iOS `.card()` modifier: rounded 22, secondary grouped background. */
@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tok.card).padding(padding)) { content() }
}

@Composable
fun SectionHeader(title: String, icon: ImageVector? = null, trailing: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        if (icon != null) Icon(icon, null, tint = Brand.accent, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
    }
}

/** Calorie ring with the remaining budget in the middle (also used by widgets). */
@Composable
fun CalorieRing(progress: Double, modifier: Modifier = Modifier, lineWidth: Dp = 14.dp, tint: Color? = null, center: @Composable BoxScope.() -> Unit = {}) {
    val track = Tok.label.copy(alpha = 0.10f)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val w = lineWidth.toPx()
            val d = size.minDimension - w
            val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(w))
            if (progress > 0.002) {
                val over = progress > 1
                val sweep = (progress.coerceIn(0.0, 1.0) * 360).toFloat()
                val brush = when {
                    over -> Brush.linearGradient(listOf(Brand.over, Brand.over))
                    tint != null -> Brush.linearGradient(listOf(tint, tint))
                    else -> Brush.sweepGradient(listOf(Brand.accent.copy(alpha = 0.75f), Brand.accent, Brand.accentDeep, Brand.accent.copy(alpha = 0.75f)), Offset(size.width / 2, size.height / 2))
                }
                drawArc(brush, -90f, sweep, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        center()
    }
}

/** Slim progress bar in nutrient color; red when over the goal. */
@Composable
fun MiniBar(value: Double, goal: Double, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val track = Tok.label.copy(alpha = 0.10f)
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val fraction = if (goal > 0) (value / goal).coerceAtMost(1.0) else 0.0
        var w = (size.width * fraction).toFloat()
        if (value > 0) w = maxOf(w, size.height)
        if (w > 0) drawRoundRect(if (goal > 0 && value > goal * 1.0001) Brand.over else color, size = Size(w, size.height), cornerRadius = r)
    }
}

@Composable
fun MacroColumn(kind: NutrientKind, value: Double, goal: Double, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value.fmt(0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(" / ${goal.fmt(0)} g", style = MaterialTheme.typography.labelSmall, color = Tok.secondary, modifier = Modifier.padding(bottom = 3.dp))
        }
        MiniBar(value, goal, Brand.color(kind))
        Text(kind.label, style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
    }
}

@Composable
fun NutrientRow(kind: NutrientKind, value: Double, goal: Double?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(kind.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${value.fmt(kind.digits)}${goal?.let { " / ${it.fmt(kind.digits)}" } ?: ""} ${kind.unit}", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
        }
        if (goal != null && goal > 0) MiniBar(value, goal, Brand.color(kind), height = 5.dp)
    }
}

fun MealType.icon(): ImageVector = when (this) {
    MealType.breakfast -> Icons.Filled.Coffee
    MealType.lunch -> Icons.Filled.Restaurant
    MealType.dinner -> Icons.Filled.NightsStay
    MealType.snack -> Icons.Filled.BakeryDining
}

/** Photo of the meal or the meal type icon on a tinted tile. */
@Composable
fun MealThumbnail(meal: Meal, size: Dp = 52.dp) {
    val bmp: Bitmap? = if (meal.hasPhoto) Store.photo(meal.id) else null
    val shape = RoundedCornerShape(size * 0.28f)
    if (bmp != null) {
        Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(shape))
    } else {
        val c = Brand.color(meal.mealType)
        Box(Modifier.size(size).clip(shape).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(meal.mealType.icon(), null, tint = c, modifier = Modifier.size(size * 0.45f))
        }
    }
}

@Composable
fun ErrorBanner(message: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.over).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun InfoBanner(message: String, icon: ImageVector = Icons.Filled.Info, tint: Color = Brand.accentDeep) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(tint.copy(alpha = 0.12f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(message, color = tint, style = MaterialTheme.typography.bodyMedium)
    }
}

/** "Heute", "Gestern" or "Mo 01.12.2026" (Date.dayTitle). */
fun dayTitle(d: LocalDate): String = when (d) {
    LocalDate.now() -> "Heute"
    LocalDate.now().minusDays(1) -> "Gestern"
    else -> "${Fmt.weekdayShort(d)} ${Fmt.date(d)}"
}

fun dayTitle(epochMs: Long) = dayTitle(Days.of(epochMs))

@Composable
fun HGap(w: Dp) = androidx.compose.foundation.layout.Spacer(Modifier.width(w))
