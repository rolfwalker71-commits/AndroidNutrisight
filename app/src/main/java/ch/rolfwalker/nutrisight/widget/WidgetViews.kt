package ch.rolfwalker.nutrisight.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GColor
import ch.rolfwalker.nutrisight.R
import ch.rolfwalker.nutrisight.core.FastingEngine
import ch.rolfwalker.nutrisight.core.FastingState
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.ui.Brand
import kotlin.math.abs

/*
 * Widget layouts, port of TodayWidget.swift, WaterWidget.swift and FastingWidget.swift (Glance instead of SwiftUI).
 * Rings and bars are bitmaps (WidgetArt). Containers hold at most 10 children (RemoteViews limit).
 * Lock screen variants (iOS accessory families) use white on a translucent dark background, like the Schichtplaner.
 */

// ---- Colors -------------------------------------------------------------------------------------------------------

/** Color(.systemBackground) and the iOS label colors, light and dark. */
internal val WBackground = ColorProvider(Color.White, Color.Black)
private val WLabel = ColorProvider(Color.Black, Color.White)
private val WSecondary = ColorProvider(Color(0x993C3C43), Color(0x99EBEBF5))
private val WSeparator = ColorProvider(Color(0x4A3C3C43), Color(0x99545458))

internal val LockBackground = GColor(Color(0x73000000))
private val LockWhite = GColor(Color.White)
private val LockSecondary = GColor(Color(0xCCFFFFFF))
private val LockTrack = Color(0x4DFFFFFF)
private val White = GColor(Color.White)

private fun c(color: Color) = GColor(color)

@Composable
private fun T(
    text: String, size: TextUnit = 12.sp, color: GColor = WLabel, weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start, maxLines: Int = 1, modifier: GlanceModifier = GlanceModifier,
) = Text(text, modifier, style = TextStyle(color = color, fontSize = size, fontWeight = weight, textAlign = align), maxLines = maxLines)

@Composable
private fun Icon(res: Int, size: Dp, tint: GColor, description: String? = null) =
    Image(ImageProvider(res), description, GlanceModifier.size(size), colorFilter = ColorFilter.tint(tint))

/** Ring bitmap with centered content (CalorieRing). */
@Composable
private fun Ring(
    progress: Double, size: Dp, line: Float, tint: Color? = null, track: Color = WidgetArt.track, overColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val ctx: Context = LocalContext.current
    val bmp = WidgetArt.ring(ctx, progress, size.value, line, tint, track, overColor)
    Box(GlanceModifier.size(size), contentAlignment = Alignment.Center) {
        Image(ImageProvider(bmp), null, GlanceModifier.size(size), contentScale = ContentScale.FillBounds)
        content()
    }
}

@Composable
private fun Bar(value: Double, goal: Double, color: Color, width: Dp, height: Dp, track: Color = WidgetArt.track, overColor: Boolean = true) {
    val ctx: Context = LocalContext.current
    val bmp = WidgetArt.bar(ctx, value, goal, color, width.value, height.value, track, overColor)
    Image(ImageProvider(bmp), null, GlanceModifier.width(width).height(height), contentScale = ContentScale.FillBounds)
}

private fun Double.kcal() = this.fmt(0)
private fun remainingWord(remaining: Double, long: Boolean) =
    if (long) (if (remaining >= 0) "kcal übrig" else "kcal drüber") else (if (remaining >= 0) "übrig" else "drüber")

private fun Dp.minus(o: Float) = (this.value - o).coerceAtLeast(8f).dp

// ---- Today (Tagesübersicht) ---------------------------------------------------------------------------------------

@Composable
internal fun TodayHome(d: WidgetDay) {
    val size = LocalSize.current
    when {
        size.width < 250.dp -> TodaySmall(d)
        size.height < 260.dp -> TodayMedium(d)
        else -> TodayLarge(d)
    }
}

@Composable
private fun TodaySmall(d: WidgetDay) {
    val s = d.s
    val size = LocalSize.current
    val ring = minOf(size.width.value - 24, size.height.value - 44).coerceIn(48f, 140f)
    Column(GlanceModifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(s.progress, ring.dp, 11f) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T(abs(s.remaining).kcal(), (ring * 0.24f).coerceIn(14f, 28f).sp, weight = FontWeight.Bold, align = TextAlign.Center)
                T(remainingWord(s.remaining, true), 10.sp, WSecondary, align = TextAlign.Center)
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        T("${s.consumed.calories.kcal()} von ${s.budget.kcal()}", 11.sp, WSecondary, align = TextAlign.Center)
    }
}

@Composable
private fun MacroBar(title: String, value: Double, goal: Double, color: Color, width: Dp) {
    Column(GlanceModifier.width(width)) {
        Row(GlanceModifier.width(width), verticalAlignment = Alignment.CenterVertically) {
            T(title, 11.sp, WSecondary, modifier = GlanceModifier.defaultWeight())
            T("${value.fmt(0)} / ${goal.fmt(0)} g", 11.sp)
        }
        Spacer(GlanceModifier.height(3.dp))
        Bar(value, goal, color, width, 5.dp)
    }
}

@Composable
private fun RingWithRemaining(d: WidgetDay, ring: Dp) {
    val s = d.s
    Ring(s.progress, ring, 12f) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T(abs(s.remaining).kcal(), 26.sp, weight = FontWeight.Bold, align = TextAlign.Center)
            T(remainingWord(s.remaining, false), 11.sp, WSecondary, align = TextAlign.Center)
        }
    }
}

@Composable
private fun TodayMedium(d: WidgetDay) {
    val s = d.s
    val size = LocalSize.current
    val ring = minOf(112f, size.height.value - 24).coerceAtLeast(60f)
    val barWidth = size.width.minus(ring + 16 + 32)
    Row(GlanceModifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        RingWithRemaining(d, ring.dp)
        Spacer(GlanceModifier.width(16.dp))
        Column(verticalAlignment = Alignment.CenterVertically) {
            MacroBar("Protein", s.consumed.protein, s.goals.protein, Brand.protein, barWidth)
            Spacer(GlanceModifier.height(10.dp))
            MacroBar("Kohlenhydrate", s.consumed.carbs, s.goals.carbs, Brand.carbs, barWidth)
            Spacer(GlanceModifier.height(10.dp))
            MacroBar("Fett", s.consumed.fat, s.goals.fat, Brand.fat, barWidth)
        }
    }
}

@Composable
private fun TodayLarge(d: WidgetDay) {
    val s = d.s
    val ctx: Context = LocalContext.current
    val size = LocalSize.current
    val inner = size.width.minus(32f)
    val barWidth = size.width.minus(104f + 16 + 32)
    Column(GlanceModifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RingWithRemaining(d, 104.dp)
            Spacer(GlanceModifier.width(16.dp))
            Column {
                MacroBar("Protein", s.consumed.protein, s.goals.protein, Brand.protein, barWidth)
                Spacer(GlanceModifier.height(8.dp))
                MacroBar("Kohlenhydrate", s.consumed.carbs, s.goals.carbs, Brand.carbs, barWidth)
                Spacer(GlanceModifier.height(8.dp))
                MacroBar("Fett", s.consumed.fat, s.goals.fat, Brand.fat, barWidth)
                Spacer(GlanceModifier.height(8.dp))
                MacroBar("Ballaststoffe", s.consumed.fiber, s.goals.fiber, Brand.accentDeep, barWidth)
            }
        }
        Spacer(GlanceModifier.height(12.dp))
        Box(GlanceModifier.fillMaxWidth().height(1.dp).background(WSeparator)) {}
        Spacer(GlanceModifier.height(12.dp))
        Column(GlanceModifier.fillMaxWidth()) {
            if (s.meals.isEmpty()) {
                T("Heute noch nichts erfasst", 13.sp, WSecondary)
            } else {
                s.meals.takeLast(3).forEachIndexed { i, meal ->
                    if (i > 0) Spacer(GlanceModifier.height(6.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        T(meal.name, 13.sp, modifier = GlanceModifier.defaultWeight())
                        T("${meal.totals.calories.kcal()} kcal", 13.sp, WSecondary)
                    }
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        val bmp = WidgetArt.weekBars(ctx, d.week.map { it.calories }, s.goals.calories, s.budget, inner.value, 36f, 6f)
        Image(ImageProvider(bmp), null, GlanceModifier.width(inner).height(36.dp), contentScale = ContentScale.FillBounds)
        Spacer(GlanceModifier.height(3.dp))
        Row(GlanceModifier.width(inner)) {
            d.week.forEach { day ->
                T(day.narrow, 9.sp, WSecondary, align = TextAlign.Center, modifier = GlanceModifier.defaultWeight())
            }
        }
    }
}

// Lock screen

@Composable
internal fun TodayLockCircle(d: WidgetDay) {
    val s = d.s
    val size = LocalSize.current
    val side = minOf(size.width.value, size.height.value).coerceAtLeast(40f) - 4
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Ring(minOf(s.progress, 1.0), side.dp, 5f, tint = Color.White, track = LockTrack, overColor = false) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(R.drawable.ic_widget_flame, 11.dp, LockWhite)
                T(abs(s.remaining).kcal(), (side * 0.24f).coerceIn(11f, 15f).sp, LockWhite, FontWeight.Bold, TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun TodayLockRect(d: WidgetDay) {
    val s = d.s
    val size = LocalSize.current
    val inner = size.width.minus(20f)
    Column(GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(R.drawable.ic_widget_flame, 15.dp, LockWhite)
            Spacer(GlanceModifier.width(4.dp))
            T("${abs(s.remaining).kcal()} kcal ${remainingWord(s.remaining, false)}", 15.sp, LockWhite, FontWeight.Bold)
        }
        Spacer(GlanceModifier.height(3.dp))
        Bar(minOf(s.progress, 1.0), 1.0, Color.White, inner, 4.dp, LockTrack, overColor = false)
        Spacer(GlanceModifier.height(3.dp))
        T("E ${s.consumed.protein.fmt(0)} · K ${s.consumed.carbs.fmt(0)} · F ${s.consumed.fat.fmt(0)} g", 11.sp, LockWhite)
    }
}

/** accessoryInline has no Android counterpart; the lock screen rectangle covers it. */

// ---- Water (Wasser) -----------------------------------------------------------------------------------------------

private fun WidgetDay.waterProgress() = if (s.waterGoalMl > 0) s.waterMl / s.waterGoalMl else 0.0

@Composable
internal fun WaterHome(d: WidgetDay) {
    val s = d.s
    val size = LocalSize.current
    val ring = minOf(size.width.value - 24, size.height.value - 60).coerceIn(44f, 130f)
    Column(GlanceModifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(d.waterProgress(), ring.dp, 10f, tint = Brand.water) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(R.drawable.ic_widget_drop, 16.dp, c(Brand.water))
                T("${(s.waterMl / 1000).fmt(2)} l", 17.sp, weight = FontWeight.Bold, align = TextAlign.Center)
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        Row(
            GlanceModifier.fillMaxWidth().height(32.dp).background(ImageProvider(R.drawable.widget_btn_water))
                .clickable(actionRunCallback<AddWaterAction>()),
            verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(R.drawable.ic_widget_plus, 13.dp, White)
            Spacer(GlanceModifier.width(4.dp))
            T("250 ml", 12.sp, White, FontWeight.Bold)
        }
    }
}

@Composable
internal fun WaterLockCircle(d: WidgetDay) {
    val s = d.s
    val size = LocalSize.current
    val side = minOf(size.width.value, size.height.value).coerceAtLeast(40f) - 4
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Ring(minOf(d.waterProgress(), 1.0), side.dp, 5f, tint = Color.White, track = LockTrack, overColor = false) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(R.drawable.ic_widget_drop, 11.dp, LockWhite)
                T((s.waterMl / 1000).fmt(1), 14.sp, LockWhite, FontWeight.Bold, TextAlign.Center)
            }
        }
    }
}

// ---- Fasting (Intervallfasten) ------------------------------------------------------------------------------------

private fun FastingState.remainingClock(now: Long) = FastingEngine.clock(end - now)
private fun ratio(goalHours: Int) = "$goalHours:${24 - goalHours}"
private fun FastingState.range() = "${Fmt.time(start)} → ${Fmt.time(end)}"

/** FastingRing: progress ring in the phase tint with the phase icon. */
@Composable
private fun FastingRing(state: FastingState, now: Long, size: Dp) {
    val look = FastingLook(state.phase)
    Ring(state.progress(now), size, (size.value * 0.09f).coerceIn(4f, 9f), tint = look.tint, overColor = false) {
        Icon(look.icon, (size.value * 0.3f).dp, c(look.tint))
    }
}

@Composable
private fun FastingIdle(goalHours: Int) {
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(R.drawable.ic_widget_timer, 28.dp, c(Brand.areaStats))
        Spacer(GlanceModifier.height(6.dp))
        T("Fasten starten", 15.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        Spacer(GlanceModifier.height(2.dp))
        T(ratio(goalHours), 12.sp, WSecondary, align = TextAlign.Center)
    }
}

@Composable
internal fun FastingHome(f: WidgetFasting) {
    val size = LocalSize.current
    if (size.width < 250.dp) FastingSmall(f) else FastingMedium(f)
}

@Composable
private fun FastingSmall(f: WidgetFasting) {
    val state = f.state ?: return FastingIdle(f.goalHours)
    val look = FastingLook(state.phase)
    val size = LocalSize.current
    val ring = minOf(78f, size.height.value - 72).coerceAtLeast(36f)
    Column(GlanceModifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        FastingRing(state, f.now, ring.dp)
        Spacer(GlanceModifier.height(6.dp))
        T(state.remainingClock(f.now), 26.sp, weight = FontWeight.Bold, align = TextAlign.Center)
        T(look.stage(state.start, f.now) + " · " + look.untilText, 10.sp, WSecondary, align = TextAlign.Center)
    }
}

@Composable
private fun FastingMedium(f: WidgetFasting) {
    val state = f.state ?: return FastingIdle(f.goalHours)
    val look = FastingLook(state.phase)
    val size = LocalSize.current
    val ring = minOf(96f, size.height.value - 24).coerceAtLeast(48f)
    Row(GlanceModifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        FastingRing(state, f.now, ring.dp)
        Spacer(GlanceModifier.width(16.dp))
        Column(GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(look.stage(state.start, f.now), 16.sp, c(look.tint), FontWeight.Bold)
                Spacer(GlanceModifier.width(6.dp))
                T(ratio(state.goalHours), 12.sp, c(look.tint), FontWeight.Bold)
            }
            T(state.remainingClock(f.now), 32.sp, weight = FontWeight.Bold)
            T(state.range(), 12.sp, WSecondary)
            if (look.isFasting) {
                Spacer(GlanceModifier.height(5.dp))
                Box(
                    GlanceModifier.background(ImageProvider(R.drawable.widget_btn_fasting)).padding(horizontal = 10.dp, vertical = 5.dp)
                        .clickable(actionRunCallback<EndFastAction>()),
                ) {
                    T("Fasten beenden", 12.sp, White, FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun FastingLockCircle(f: WidgetFasting) {
    val size = LocalSize.current
    val side = minOf(size.width.value, size.height.value).coerceAtLeast(40f) - 4
    val state = f.state
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (state == null) {
            Icon(R.drawable.ic_widget_timer, 22.dp, LockWhite, "Fasten starten")
        } else {
            Ring(state.progress(f.now), side.dp, 5f, tint = Color.White, track = LockTrack, overColor = false) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(FastingLook(state.phase).icon, 11.dp, LockWhite)
                    T(state.remainingClock(f.now), (side * 0.22f).coerceIn(10f, 14f).sp, LockWhite, FontWeight.Bold, TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun FastingLockRect(f: WidgetFasting) {
    val size = LocalSize.current
    val inner = size.width.minus(20f)
    val state = f.state
    Column(GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(R.drawable.ic_widget_timer, 15.dp, LockWhite)
                Spacer(GlanceModifier.width(4.dp))
                T("Intervallfasten", 15.sp, LockWhite, FontWeight.Bold)
            }
            T("Tippen zum Starten", 12.sp, LockSecondary)
        } else {
            val look = FastingLook(state.phase)
            Row(GlanceModifier.width(inner), verticalAlignment = Alignment.CenterVertically) {
                Icon(look.icon, 14.dp, LockWhite)
                Spacer(GlanceModifier.width(4.dp))
                T(look.stage(state.start, f.now), 14.sp, LockWhite, FontWeight.Bold, modifier = GlanceModifier.defaultWeight())
                T(ratio(state.goalHours), 11.sp, LockWhite, FontWeight.Bold)
            }
            T(state.remainingClock(f.now) + " h", 20.sp, LockWhite, FontWeight.Bold)
            Bar(state.progress(f.now), 1.0, Color.White, inner, 4.dp, LockTrack, overColor = false)
            Spacer(GlanceModifier.height(2.dp))
            T(state.range(), 11.sp, LockSecondary)
        }
    }
}
