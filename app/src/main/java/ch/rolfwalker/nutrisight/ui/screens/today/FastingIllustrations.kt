package ch.rolfwalker.nutrisight.ui.screens.today

import android.provider.Settings as SystemSettings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Tok
import kotlin.math.roundToInt

// Explanatory graphics for the fasting guide (FastingIllustrations.swift): animated, respect "remove animations".

@Composable
private fun reduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching { SystemSettings.Global.getFloat(ctx.contentResolver, SystemSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/** 24-hour bar: fasting and eating window, fills when it appears. */
@Composable
fun FastingDayBar(goalHours: Int = 16) {
    val reduce = reduceMotion()
    val shown = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessVeryLow)) }
    val fast = goalHours / 24f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp))) {
            val w = maxWidth - 3.dp
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Segment(Brand.areaStats, Icons.Filled.Bedtime, "$goalHours h fasten", Modifier.width(w * fast * shown.value))
                Segment(Brand.accent, Icons.Filled.Restaurant, "${24 - goalHours} h essen", Modifier.width(w * (1 - fast) * shown.value))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("0", "6", "12", "18", "24").forEachIndexed { i, h ->
                Text("$h h", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
                if (i < 4) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Segment(color: Color, icon: ImageVector, text: String, modifier: Modifier) {
    Box(
        modifier.fillMaxHeight().background(Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color))),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 6.dp)) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(14.dp))
            Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

/** Path through the stages: dots along a line, a marker moves from station to station. */
@Composable
fun FastingStageTrack() {
    val icons = listOf(Icons.Filled.Restaurant, Icons.Filled.LocalFireDepartment, Icons.Filled.NightsStay, Icons.Filled.HourglassTop, Icons.Filled.Star, Icons.Filled.Eco)
    val colors = listOf(Brand.accent, Brand.carbs, Brand.areaBody, Brand.areaStats, Brand.protein, Brand.areaStats)
    val labels = listOf("0 h", "4 h", "8 h", "12 h", "16 h", "18 h")
    val reduce = reduceMotion()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(3200, easing = FastOutSlowInEasing)) }
    val pulse = if (reduce) 1f else rememberInfiniteTransition(label = "pulse")
        .animateFloat(1f, 1.12f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse").value
    val track = Tok.label.copy(alpha = 0.08f)
    val n = icons.size
    BoxWithConstraints(Modifier.fillMaxWidth().height(70.dp)) {
        val step = (maxWidth - 36.dp) / (n - 1)
        Canvas(Modifier.fillMaxWidth().height(40.dp)) {
            val y = 20.dp.toPx()
            val x0 = 18.dp.toPx()
            val len = step.toPx() * (n - 1)
            drawLine(track, Offset(x0, y), Offset(x0 + len, y), 6.dp.toPx(), StrokeCap.Round)
            if (progress.value > 0) drawLine(
                Brush.horizontalGradient(listOf(Brand.areaStats.copy(alpha = 0.75f), Brand.areaStats)),
                Offset(x0, y), Offset(x0 + len * progress.value, y), 6.dp.toPx(), StrokeCap.Round,
            )
        }
        val current = (progress.value * (n - 1)).roundToInt()
        for (i in 0 until n) {
            val reached = progress.value * (n - 1) >= i - 0.01f
            Column(
                Modifier.offset(x = step * i - 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier.size(40.dp).scale(if (reached && i == current) pulse else 1f).clip(CircleShape)
                        .background(if (reached) colors[i] else Tok.secondary.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icons[i], null, tint = Color.White, modifier = Modifier.size(19.dp)) }
                Text(labels[i], style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Tok.secondary)
            }
        }
    }
}

/** Breathing ring for "your timer": shows how the app displays the progress. */
@Composable
fun FastingDemoRing() {
    val reduce = reduceMotion()
    val value = if (reduce) 0.7f else rememberInfiniteTransition(label = "ring")
        .animateFloat(0f, 0.85f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ring").value
    Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(110.dp)) {
            val w = 14.dp.toPx()
            val d = size.minDimension - w
            val tl = Offset(w / 2, w / 2)
            drawArc(Brand.areaStats.copy(alpha = 0.15f), 0f, 360f, false, tl, Size(d, d), style = Stroke(w))
            drawArc(Brand.areaStats, -90f, 360f * value, false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Timer, null, tint = Brand.areaStats, modifier = Modifier.size(20.dp))
            Text("hh:mm", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("noch", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
        }
    }
}
