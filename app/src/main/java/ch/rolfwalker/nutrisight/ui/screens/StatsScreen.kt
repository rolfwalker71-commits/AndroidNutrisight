package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.stats.Journal
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.EmptyStateView
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.NutrientRow
import ch.rolfwalker.nutrisight.ui.SectionHeader
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.screens.stats.AdaptiveTDEECard
import ch.rolfwalker.nutrisight.ui.screens.stats.AreaScreen
import ch.rolfwalker.nutrisight.ui.screens.stats.BarChart
import ch.rolfwalker.nutrisight.ui.screens.stats.BarPoint
import ch.rolfwalker.nutrisight.ui.screens.stats.CardColumn
import ch.rolfwalker.nutrisight.ui.screens.stats.Donut
import ch.rolfwalker.nutrisight.ui.screens.stats.FastingStatsCard
import ch.rolfwalker.nutrisight.ui.screens.stats.LineChart
import ch.rolfwalker.nutrisight.ui.screens.stats.NutrientGapsCard
import ch.rolfwalker.nutrisight.ui.screens.stats.Segmented
import ch.rolfwalker.nutrisight.ui.screens.stats.SleepCard
import ch.rolfwalker.nutrisight.ui.screens.stats.WeeklyReportCard
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max

/** Statistik tab (StatsView.swift). */
@Composable
fun StatsScreen() {
    var range by rememberSaveable { mutableIntStateOf(7) }
    val data = Store.data
    val settings = Settings.data
    val goals = settings.goals
    val today = LocalDate.now()

    // Meals of the last 91 days (the iOS query), all weights and fasting records.
    val meals = remember(data) {
        val since = Fmt.zdt(System.currentTimeMillis()).minusDays(91).toInstant().toEpochMilli()
        data.meals.filter { it.date >= since }.sortedBy { it.date }
    }
    val weights = remember(data) { data.weights.sortedBy { it.date } }
    val fasts = remember(data) { Store.fastingRecords }

    val days = remember(meals, range) { Journal.dailyTotals(range, today, meals) }
    val loggedDays = days.filter { it.logged }
    val average = if (loggedDays.isEmpty()) Nutrients.zero else loggedDays.fold(Nutrients.zero) { a, d -> a + d.totals } * (1.0 / loggedDays.size)

    AreaScreen("Statistik", Brand.areaStats) {
        Segmented(listOf(7 to "7 Tage", 30 to "30 Tage", 90 to "90 Tage"), range, { range = it })

        if (loggedDays.isEmpty()) {
            Card {
                EmptyStateView(
                    IllustrationKind.chart, "Noch keine Daten",
                    "Sobald du Mahlzeiten erfasst, erscheinen hier Verläufe, Makro-Verteilung und Auffälligkeiten.",
                    Modifier.fillMaxWidth(),
                )
            }
        } else {
            Highlights(average, loggedDays.size, range, loggedDays.count { abs(it.totals.calories - goals.calories) <= goals.calories * 0.1 })
            CaloriesChart(days, goals.calories, range)
            MacroCard(average)
            NutrientsCard(average, goals)
            InsightsCard(loggedDays, average, goals)
        }
        ExtraInsights(meals, weights.map { it.date to it.kg }, fasts, settings.fastingEnabled)
        if (weights.size >= 2) WeightCard(weights.map { it.date to it.kg }, range)
    }
}

// ---- Additional evaluations (fixed periods, independent of the selection above) -----------------------------------

@Composable
private fun ExtraInsights(
    meals: List<ch.rolfwalker.nutrisight.core.Meal>,
    weights: List<Pair<Long, Double>>,
    fasts: List<ch.rolfwalker.nutrisight.core.FastingRecord>,
    fastingEnabled: Boolean,
) {
    val dailyKcalAll = remember(meals) { Journal.dailyKcal(meals) }
    val since14 = Fmt.zdt(System.currentTimeMillis()).minusDays(14).toInstant().toEpochMilli()
    val recent = remember(meals) { meals.filter { it.date >= since14 } }
    val loggedCount = recent.map { it.day }.toSet().size
    val average = if (loggedCount > 0) Journal.totals(recent) * (1.0 / loggedCount) else Nutrients.zero

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        WeeklyReportCard()
        AdaptiveTDEECard(dailyKcalAll, weights)
        NutrientGapsCard(average, loggedCount)
        if (fastingEnabled || fasts.isNotEmpty()) FastingStatsCard(fasts)
        SleepCard(remember(dailyKcalAll) { dailyKcalAll.toMap() })
    }
}

// ---- Cards ----------------------------------------------------------------------------------------------------------

@Composable
private fun Highlights(average: Nutrients, logged: Int, range: Int, inRange: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Ø Kalorien", "${average.calories.fmt(0)} kcal", Icons.Filled.LocalFireDepartment, Brand.carbs, Modifier.weight(1f))
            Tile("Ø Protein", "${average.protein.fmt(0)} g", Icons.Filled.Bolt, Brand.protein, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Erfasste Tage", "$logged von $range", Icons.Filled.CalendarMonth, Brand.areaStats, Modifier.weight(1f))
            Tile("Im Ziel (±10 %)", "$inRange Tage", Icons.Filled.TrackChanges, Brand.accent, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tile(title: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Card(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(title, style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
        }
    }
}

@Composable
private fun CaloriesChart(days: List<Journal.DayTotals>, goal: Double, range: Int) {
    val stride = if (range <= 7) 1 else if (range <= 30) 7 else 14
    CardColumn {
        SectionHeader("Kalorien pro Tag", Icons.Filled.BarChart)
        BarChart(
            bars = days.mapIndexed { i, d ->
                BarPoint(
                    d.totals.calories,
                    if (d.totals.calories > goal * 1.1) Brand.over else Brand.accent,
                    if (d.logged) 1f else 0.25f,
                    if (i % stride == 0) Fmt.dayMonth(d.date) else null,
                )
            },
            rule = goal,
            ruleLabel = "Ziel ${goal.fmt(0)}",
            height = 200.dp,
        )
    }
}

@Composable
private fun MacroCard(average: Nutrients) {
    val p = average.protein * 4
    val c = average.carbs * 4
    val f = average.fat * 9
    val total = max(p + c + f, 1.0)
    CardColumn {
        SectionHeader("Verteilung der Makros", Icons.Filled.PieChart, trailing = "Ø pro Tag")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Donut(listOf(p to Brand.protein, c to Brand.carbs, f to Brand.fat), Modifier.size(130.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Legend("Protein", p / total, average.protein, Brand.protein)
                Legend("Kohlenhydrate", c / total, average.carbs, Brand.carbs)
                Legend("Fett", f / total, average.fat, Brand.fat)
            }
        }
    }
}

@Composable
private fun Legend(title: String, share: Double, grams: Double, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Column {
            Text("$title · ${(share * 100).toInt()} %", style = MaterialTheme.typography.bodyMedium)
            Text("${grams.fmt(0)} g", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
        }
    }
}

@Composable
private fun NutrientsCard(average: Nutrients, goals: Nutrients) {
    CardColumn {
        SectionHeader("Nährstoffe im Schnitt", Icons.Filled.Eco, trailing = "Ø / Ziel")
        (listOf(NutrientKind.fiber, NutrientKind.sugar, NutrientKind.saturatedFat, NutrientKind.sodium) + NutrientKind.micros).forEach { kind ->
            NutrientRow(kind, average[kind], goals[kind])
        }
    }
}

@Composable
private fun InsightsCard(loggedDays: List<Journal.DayTotals>, average: Nutrients, goals: Nutrients) {
    val proteinDays = loggedDays.count { it.totals.protein >= goals.protein * 0.9 }
    val best = loggedDays.minByOrNull { abs(it.totals.calories - goals.calories) }
    val highest = loggedDays.maxByOrNull { it.totals.calories }
    CardColumn(spacing = 10) {
        SectionHeader("Auffälligkeiten", Icons.Filled.AutoAwesome)
        Insight(Icons.Filled.Bolt, Brand.protein, "Protein-Ziel (≥ 90 %) an $proteinDays von ${loggedDays.size} Tagen erreicht.")
        if (best != null) Insight(Icons.Filled.TrackChanges, Brand.accent, "Am nächsten am Kalorienziel: ${Fmt.weekdayLong(best.date)}, ${Fmt.date(best.date)} mit ${best.totals.calories.fmt(0)} kcal.")
        if (highest != null && highest.totals.calories > goals.calories * 1.15) {
            Insight(Icons.Filled.NorthEast, Brand.over, "Höchster Tag: ${Fmt.weekdayLong(highest.date)} mit ${highest.totals.calories.fmt(0)} kcal.")
        }
        if (average.sodium > goals.sodium * 1.1) {
            Insight(Icons.Filled.WaterDrop, Brand.carbs, "Natrium im Schnitt ${average.sodium.fmt(0)} mg – über dem Ziel von ${goals.sodium.fmt(0)} mg.")
        }
        if (average.fiber < goals.fiber * 0.7) {
            Insight(Icons.Filled.Eco, Brand.accentDeep, "Ballaststoffe im Schnitt nur ${average.fiber.fmt(0)} g (Ziel ${goals.fiber.fmt(0)} g).")
        }
    }
}

@Composable
private fun Insight(icon: ImageVector, color: Color, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(18.dp)) }
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun WeightCard(weights: List<Pair<Long, Double>>, range: Int) {
    val since = Fmt.zdt(System.currentTimeMillis()).minusDays(range.toLong()).toInstant().toEpochMilli()
    val points = weights.filter { it.first >= since }
    CardColumn {
        SectionHeader("Gewicht", Icons.Filled.MonitorWeight)
        if (points.size >= 2) {
            LineChart(points, Brand.accent, height = 140.dp)
        } else {
            Text("Im gewählten Zeitraum gibt es zu wenige Messwerte.", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
        }
    }
}
