package ch.rolfwalker.nutrisight.ui.screens.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.nutrisight.capture.MealActions
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.HealthState
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.WeekBudget
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.core.sumNutrients
import ch.rolfwalker.nutrisight.services.Coach
import ch.rolfwalker.nutrisight.services.CoachTip
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.CalorieRing
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.CaptureAction
import ch.rolfwalker.nutrisight.ui.Illustration
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.MacroColumn
import ch.rolfwalker.nutrisight.ui.MealThumbnail
import ch.rolfwalker.nutrisight.ui.MiniBar
import ch.rolfwalker.nutrisight.ui.NutrientRow
import ch.rolfwalker.nutrisight.ui.SectionHeader
import ch.rolfwalker.nutrisight.ui.Tabs
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.icon
import ch.rolfwalker.nutrisight.ui.screens.MealEditorScreen
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

/** Cards of one day (DayContent in TodayView.swift). */
@Composable
fun DayContent(date: LocalDate) {
    val s = Settings.data
    val meals = Store.meals(date)
    val water = Store.water(date)
    val isToday = date == LocalDate.now()
    val totals: Nutrients = meals.sumNutrients { it.totals }
    val goals = s.goals
    val bonusAll = if (s.activityBonusEnabled) (HealthState.todayActiveKcal * s.activityBonusPercent / 100).roundToLong().toDouble() else 0.0
    val bonus = if (isToday) bonusAll else 0.0
    val weekStart = Days.weekStart(date)
    val week = WeekBudget.make(date, LocalDate.now(), WeekBudget.kcalByDay(Store.meals(weekStart, weekStart.plusDays(7))), goals.calories, bonusAll)
    // Daily budget: the fixed daily goal or (when enabled) the rest of the week spread evenly.
    val budget = if (isToday && s.dynamicDailyBudget) week.dynamicToday + bonus else goals.calories + bonus
    val waterMl = water.sumOf { it.ml }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MealsCard(meals, isToday, budget - totals.calories)
        SummaryCard(totals, goals, budget, bonus)
        WeekBudgetCard(week, s.dynamicDailyBudget)
        if (isToday && s.fastingEnabled) FastingCard()
        if (isToday) CoachCard(Coach.tip(totals, goals, budget, meals, s.goalMode))
        WaterCard(waterMl, s.waterGoalMl, water.lastOrNull())
        if (meals.isNotEmpty()) MicrosCard(totals, goals)
    }
}

// ---- Meals --------------------------------------------------------------------------------------------------------

/** At the top: meals with quick capture. That is what one wants most of the time when opening the app. */
@Composable
private fun MealsCard(meals: List<Meal>, isToday: Boolean, left: Double) {
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionHeader("Mahlzeiten", Icons.Filled.Restaurant, if (meals.isEmpty()) null else "${meals.size}") }
                Spacer(Modifier.width(8.dp))
                Text(
                    "${abs(left).fmt(0)} kcal ${if (left >= 0) "übrig" else "drüber"}",
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                    color = if (left >= 0) Tok.secondary else Brand.over,
                )
            }
            CaptureButtons()
            if (meals.isEmpty()) {
                Text(
                    if (isToday) "Noch nichts erfasst. Ein Foto genügt, Zutaten und Nährwerte erkennt die KI."
                    else "Keine Einträge an diesem Tag. Wechsle den Tag oder erfasse nachträglich eine Mahlzeit.",
                    style = MaterialTheme.typography.bodyMedium, color = Tok.secondary,
                )
            } else {
                for (type in MealType.entries) {
                    val group = meals.filter { it.mealType == type }
                    if (group.isEmpty()) continue
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(type.icon(), null, tint = Brand.color(type), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(type.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Brand.color(type), modifier = Modifier.weight(1f))
                            Text("${group.sumOf { it.totals.calories }.fmt(0)} kcal", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
                        }
                        for (meal in group) androidx.compose.runtime.key(meal.id) { SwipeableMealRow(meal) }
                    }
                }
            }
        }
    }
}

/** Quick capture (the «+» tab opens the full menu). */
@Composable
private fun CaptureButtons() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(CaptureAction.photo, Icons.Filled.CameraAlt, "Foto"),
            Triple(CaptureAction.barcode, Icons.Filled.QrCodeScanner, "Barcode"),
            Triple(CaptureAction.text, Icons.Filled.ChatBubble, "Text"),
            Triple(CaptureAction.search, Icons.Filled.Search, "Suche"),
        ).forEach { (action, icon, label) ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Brand.accent.copy(alpha = 0.12f))
                    .clickable { Tabs.openCapture(action) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(icon, null, tint = Brand.accentDeep, modifier = Modifier.size(20.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Brand.accentDeep, maxLines = 1)
            }
        }
    }
}

/** Meal row: tap edits, long press opens the menu, swipe right logs again, swipe left deletes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableMealRow(meal: Meal) {
    val nav = LocalNav.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state,
        backgroundContent = {
            val dir = state.dismissDirection
            val (color, icon, align) = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> Triple(Brand.accent, Icons.Filled.Replay, Alignment.CenterStart)
                SwipeToDismissBoxValue.EndToStart -> Triple(Brand.over, Icons.Filled.Delete, Alignment.CenterEnd)
                else -> Triple(Color.Transparent, null, Alignment.Center)
            }
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(color).padding(horizontal = 16.dp), contentAlignment = align) {
                if (icon != null) Icon(icon, null, tint = Color.White)
            }
        },
        onDismiss = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> { MealActions.relog(meal); scope.launch { state.reset() } }
                SwipeToDismissBoxValue.EndToStart -> MealActions.delete(meal)
                else -> {}
            }
        },
    ) {
        Box(Modifier.background(Tok.card)) {
            MealRow(meal, Modifier.combinedClickable(
                onClick = { nav.push { MealEditorScreen(meal.id) } },
                onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true },
            ))
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem({ Text("Bearbeiten") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                    onClick = { menu = false; nav.push { MealEditorScreen(meal.id) } })
                DropdownMenuItem({ Text("Nochmal heute essen") }, leadingIcon = { Icon(Icons.Filled.Replay, null) },
                    onClick = { menu = false; MealActions.relog(meal) })
                DropdownMenuItem(
                    { Text(if (meal.isFavorite) "Favorit entfernen" else "Als Favorit") },
                    leadingIcon = { Icon(if (meal.isFavorite) Icons.Filled.StarBorder else Icons.Filled.Star, null) },
                    onClick = { menu = false; Store.setFavorite(meal.id, !meal.isFavorite) },
                )
                DropdownMenuItem({ Text("Löschen", color = Brand.over) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Brand.over) },
                    onClick = { menu = false; MealActions.delete(meal) })
            }
        }
    }
}

/** One meal: thumbnail, name, time · grams · macros, kcal (MealRow). */
@Composable
fun MealRow(meal: Meal, modifier: Modifier = Modifier) {
    val t = meal.totals
    Row(modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MealThumbnail(meal)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(meal.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (meal.isFavorite) Icon(Icons.Filled.Star, null, tint = Tok.yellow, modifier = Modifier.size(12.dp))
            }
            Text(
                "${Fmt.time(meal.date)} · ${meal.totalGrams.fmt(0)} g · E ${t.protein.fmt(0)} K ${t.carbs.fmt(0)} F ${t.fat.fmt(0)}",
                style = MaterialTheme.typography.labelSmall, color = Tok.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(t.calories.fmt(0), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("kcal", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
        }
    }
}

// ---- Summary ------------------------------------------------------------------------------------------------------

@Composable
private fun SummaryCard(totals: Nutrients, goals: Nutrients, budget: Double, bonus: Double) {
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                val left = budget - totals.calories
                CalorieRing(totals.calories / maxOf(budget, 1.0), Modifier.size(150.dp), lineWidth = 16.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(abs(left).fmt(0), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text(if (left >= 0) "kcal übrig" else "kcal drüber", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stat("Gegessen", totals.calories.fmt(0), Icons.Filled.Restaurant)
                    Stat("Budget", budget.fmt(0), Icons.Filled.GpsFixed)
                    if (bonus > 0) Stat("Aktivität", "+${bonus.fmt(0)}", Icons.AutoMirrored.Filled.DirectionsRun)
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = Tok.separator)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MacroColumn(NutrientKind.protein, totals.protein, goals.protein, Modifier.weight(1f))
                MacroColumn(NutrientKind.carbs, totals.carbs, goals.carbs, Modifier.weight(1f))
                MacroColumn(NutrientKind.fat, totals.fat, goals.fat, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Stat(title: String, value: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = Brand.accent, modifier = Modifier.size(20.dp))
        Column {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(title, style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
        }
    }
}

// ---- Week budget --------------------------------------------------------------------------------------------------

/** Weekly budget: how much of the week is used and what is left per remaining day (WeekBudgetCard). */
@Composable
fun WeekBudgetCard(week: WeekBudget, dynamic: Boolean) {
    val over = week.remaining < 0
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionHeader("Wochenbudget", Icons.Filled.CalendarMonth) }
                Text("${Fmt.dayMonth(week.weekStart)} – ${Fmt.dayMonth(week.weekEnd)}", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(abs(week.remaining).fmt(0), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = if (over) Brand.over else Tok.label)
                Text(
                    if (over) "kcal über dem Wochenbudget" else "kcal übrig in dieser Woche",
                    style = MaterialTheme.typography.bodyMedium, color = Tok.secondary, modifier = Modifier.padding(bottom = 5.dp),
                )
            }
            MiniBar(week.consumed, week.budget, if (over) Brand.over else Brand.accent, height = 8.dp)
            Text("${week.consumed.fmt(0)} von ${week.budget.fmt(0)} kcal", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
            DayBars(week)
            week.restPerDay?.let { perDay ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Tok.secondary, modifier = Modifier.size(16.dp))
                    Text(perDayText(week, perDay, dynamic), style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
                }
            }
        }
    }
}

private fun perDayText(week: WeekBudget, perDay: Double, dynamic: Boolean): String {
    val days = if (week.remainingDays == 1) "heute" else "pro Tag bis Sonntag (${week.remainingDays} Tage)"
    if (perDay <= 0) return "Für den Rest der Woche bleibt kein Spielraum."
    val base = "Rest ${perDay.fmt(0)} kcal $days."
    return if (dynamic) "$base Das Tagesbudget oben folgt diesem Wert." else base
}

/** Seven day bars: Monday to Sunday against the daily goal. */
@Composable
private fun DayBars(week: WeekBudget) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        for (day in week.days) {
            val ratio = minOf(day.kcal / maxOf(week.goalPerDay, 1.0), 1.4)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(4.dp)).background(Tok.secondary.copy(alpha = 0.15f)), contentAlignment = Alignment.BottomCenter) {
                    val fill = when {
                        day.isFuture -> Color.Transparent
                        day.kcal > week.goalPerDay * 1.05 -> Brand.over
                        else -> Brand.accent
                    }
                    Box(Modifier.fillMaxWidth().height((46 * ratio / 1.4).dp).clip(RoundedCornerShape(4.dp)).background(fill))
                }
                Text(
                    Fmt.weekdayShort(day.date), style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal, color = if (day.isToday) Tok.label else Tok.secondary,
                )
            }
        }
    }
}

// ---- Coach --------------------------------------------------------------------------------------------------------

@Composable
private fun CoachCard(tip: CoachTip) {
    val tint = when (tip.tone) {
        CoachTip.Tone.positive -> Brand.accent
        CoachTip.Tone.attention -> Brand.over
        CoachTip.Tone.neutral -> Brand.protein
    }
    val icon = when (tip.icon) {
        CoachTip.Icon.sunrise -> Icons.Filled.WbTwilight
        CoachTip.Icon.camera -> Icons.Filled.CameraAlt
        CoachTip.Icon.warning -> Icons.Filled.Error
        CoachTip.Icon.salt -> Icons.Filled.WaterDrop
        CoachTip.Icon.protein -> Icons.Filled.Bolt
        CoachTip.Icon.leaf -> Icons.Filled.Eco
        CoachTip.Icon.check -> Icons.Filled.Verified
        CoachTip.Icon.fork -> Icons.Filled.Restaurant
        CoachTip.Icon.thumbsUp -> Icons.Filled.ThumbUp
    }
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(tip.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(tip.body, style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
            }
        }
    }
}

// ---- Water --------------------------------------------------------------------------------------------------------

@Composable
private fun WaterCard(waterMl: Double, goalMl: Double, last: ch.rolfwalker.nutrisight.core.WaterEntry?) {
    val haptic = LocalHapticFeedback.current
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Illustration(IllustrationKind.water, 38.dp)
                Text("Wasser", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Brand.water, modifier = Modifier.weight(1f))
                Text("${waterMl.fmt(0)} / ${goalMl.fmt(0)} ml", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
            }
            MiniBar(waterMl, goalMl, Brand.water, height = 8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (ml in listOf(150, 250, 500)) {
                    OutlinedButton(
                        onClick = { MealActions.addWater(ml.toDouble()); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Brand.water.copy(alpha = 0.12f), contentColor = Brand.water),
                        border = null,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    ) { Text("+$ml", fontWeight = FontWeight.SemiBold) }
                }
                OutlinedButton(
                    onClick = { last?.let { MealActions.delete(it) } },
                    enabled = last != null,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Tok.fill, contentColor = Tok.secondary),
                    border = null,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) { Icon(Icons.AutoMirrored.Filled.Undo, "Rückgängig", modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

// ---- Micros -------------------------------------------------------------------------------------------------------

@Composable
private fun MicrosCard(totals: Nutrients, goals: Nutrients) {
    var show by rememberSaveable { mutableStateOf(false) }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.clickable { show = !show }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionHeader("Nährstoffe im Detail", Icons.Filled.Eco) }
                Icon(if (show) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = Tok.secondary)
            }
            AnimatedVisibility(show) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (kind in NutrientKind.detail + NutrientKind.micros) NutrientRow(kind, totals[kind], goals[kind])
                }
            }
        }
    }
}

