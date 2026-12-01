package ch.rolfwalker.nutrisight.ui.screens.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.nutrisight.core.FastingRecord
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.TDEE
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.health.HealthSync
import ch.rolfwalker.nutrisight.stats.AdaptiveEstimate
import ch.rolfwalker.nutrisight.stats.AdaptiveTDEE
import ch.rolfwalker.nutrisight.stats.FastingSummary
import ch.rolfwalker.nutrisight.stats.NutrientGap
import ch.rolfwalker.nutrisight.stats.NutrientGaps
import ch.rolfwalker.nutrisight.stats.SleepAnalysis
import ch.rolfwalker.nutrisight.stats.SleepInsight
import ch.rolfwalker.nutrisight.stats.WeeklyReport
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.MiniBar
import ch.rolfwalker.nutrisight.ui.SectionHeader
import ch.rolfwalker.nutrisight.ui.Tok
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.min

// ---- Real calorie need ----------------------------------------------------------------------------------------------

/** [daily]: kcal per logged day; [weights]: (epoch ms, kg). */
@Composable
fun AdaptiveTDEECard(daily: List<Pair<LocalDate, Double>>, weights: List<Pair<Long, Double>>) {
    val s = Settings.data
    val estimate: AdaptiveEstimate? = remember(daily, weights) { AdaptiveTDEE.estimateByDay(daily, weights) }
    val formulaTDEE: Double? = if (Settings.canCalculateGoals) TDEE.tdee(s.sex!!, s.heightCm!!, s.weightKg!!, s.birthYear!!, s.activity) else null
    var confirmApply by remember { mutableStateOf(false) }

    CardColumn {
        SectionHeader("Dein tatsächlicher Bedarf", Icons.Filled.GpsFixed)
        val e = estimate
        if (e != null) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(e.tdee.fmt(0), fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("kcal pro Tag", color = Tok.secondary, modifier = Modifier.padding(bottom = 6.dp))
                Spacer(Modifier.weight(1f))
                val high = e.confidence == AdaptiveEstimate.Confidence.high
                Text(
                    if (high) "sicher" else "grob",
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp).clip(CircleShape).background((if (high) Brand.accent else Brand.carbs).copy(alpha = 0.18f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (formulaTDEE != null) {
                val diff = e.tdee - formulaTDEE
                Text(
                    "Die Formel sagt ${formulaTDEE.fmt(0)} kcal – dein Körper verbraucht ${abs(diff).fmt(0)} kcal ${if (diff >= 0) "mehr" else "weniger"}.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Berechnet aus ${e.loggedDays} erfassten Tagen (Ø ${e.averageIntake.fmt(0)} kcal) und ${e.weighIns} Wägungen (${if (e.weightChangePerWeek >= 0) "+" else ""}${e.weightChangePerWeek.fmt(2)} kg pro Woche). Je vollständiger du erfasst, desto genauer.",
                style = MaterialTheme.typography.bodySmall, color = Tok.secondary,
            )
            OutlinedButton(onClick = { confirmApply = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kalorienziel daraus berechnen")
            }
            if (confirmApply) {
                val goal = AdaptiveTDEE.goal(e.tdee, s.goalMode)
                AlertDialog(
                    onDismissRequest = { confirmApply = false },
                    title = { Text("Kalorienziel auf ${goal.fmt(0)} kcal setzen?") },
                    text = { Text("Berücksichtigt dein Ziel «${s.goalMode.label}». Die automatische Zielberechnung aus der Formel wird dafür ausgeschaltet.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmApply = false
                            Settings.update { it.copy(autoGoals = false, goals = it.goals.with(NutrientKind.calories, goal)) }
                        }) { Text("Ziel setzen (Automatik aus)") }
                    },
                    dismissButton = { TextButton(onClick = { confirmApply = false }) { Text("Abbrechen") } },
                )
            }
        } else {
            val since = LocalDate.now().minusDays(28)
            val sinceMs = Fmt.zdt(System.currentTimeMillis()).minusDays(28).toInstant().toEpochMilli()
            val loggedCount = daily.count { !it.first.isBefore(since) }
            val weighCount = weights.count { it.first >= sinceMs }
            Text(
                "Sobald mindestens 12 Tage erfasst und 4 Gewichte über mehr als 10 Tage eingetragen sind, berechnet NutriSight aus beidem deinen echten Kalorienbedarf.",
                style = MaterialTheme.typography.bodyMedium, color = Tok.secondary,
            )
            ProgressRow("Erfasste Tage (28 Tage)", loggedCount.toDouble(), 12.0, Brand.accent)
            ProgressRow("Gewichtsmessungen", weighCount.toDouble(), 4.0, Brand.areaBody)
        }
    }
}

@Composable
private fun ProgressRow(title: String, value: Double, goal: Double, color: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text("${min(value, goal).toInt()} / ${goal.toInt()}", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
        }
        MiniBar(min(value, goal), goal, color, height = 5.dp)
    }
}

// ---- Nutrient gaps --------------------------------------------------------------------------------------------------

@Composable
fun NutrientGapsCard(average: Nutrients, loggedDays: Int) {
    val goals = Settings.goals
    // The BLV lookup reads the embedded database: compute off the main thread.
    val gaps by produceState<List<NutrientGap>?>(null, average, goals, loggedDays) {
        value = if (loggedDays >= 5) withContext(Dispatchers.Default) { NutrientGaps.analyze(average, goals) } else emptyList()
    }
    CardColumn {
        SectionHeader("Nährstofflücken", Icons.Filled.Spa, trailing = "letzte 14 Tage")
        val list = gaps
        when {
            loggedDays < 5 -> Text("Dafür braucht es mindestens 5 erfasste Tage.", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
            list == null -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            list.isEmpty() -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Verified, null, tint = Brand.accent, modifier = Modifier.size(20.dp))
                Text("Keine auffälligen Lücken – alle verfolgten Nährstoffe liegen bei mindestens 70 % des Ziels.", style = MaterialTheme.typography.bodyMedium, color = Brand.accent)
            }
            else -> {
                list.forEach { gap ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(gap.kind.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("${(gap.percentOfGoal * 100).toInt()} % des Ziels", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
                        }
                        MiniBar(gap.percentOfGoal, 1.0, Brand.color(gap.kind), height = 6.dp)
                        if (gap.sources.isNotEmpty()) {
                            Text(
                                "Gute Quellen: " + gap.sources.joinToString(", ") { src ->
                                    src.amountPer100g?.let { "${src.name} (${it.fmt(1)} ${gap.kind.unit})" } ?: src.name
                                },
                                style = MaterialTheme.typography.bodySmall, color = Tok.secondary,
                            )
                        }
                    }
                }
                Text("Mengen pro 100 g laut Schweizer Nährwertdatenbank.", style = MaterialTheme.typography.labelSmall, color = Tok.tertiary)
            }
        }
    }
}

// ---- Fasting --------------------------------------------------------------------------------------------------------

@Composable
fun FastingStatsCard(records: List<FastingRecord>) {
    val summary = remember(records) { FastingSummary.make(records) }
    CardColumn(spacing = 10) {
        SectionHeader("Intervallfasten", Icons.Filled.Timer)
        if (summary != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FastStat("Serie", "${summary.streak}", Modifier.weight(1f))
                FastStat("Geschafft", "${(summary.successRate * 100).toInt()} %", Modifier.weight(1f))
                FastStat("Ø Dauer", "${summary.averageHours.fmt(1)} h", Modifier.weight(1f))
                FastStat("Längste", "${summary.longestHours.fmt(1)} h", Modifier.weight(1f))
            }
        } else {
            Text("Noch keine abgeschlossene Fastenphase.", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
        }
    }
}

@Composable
private fun FastStat(title: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(title, style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
    }
}

// ---- Sleep ----------------------------------------------------------------------------------------------------------

/** Only shown when reading from Health Connect is on (like iOS with Apple Health). */
@Composable
fun SleepCard(dailyKcal: Map<LocalDate, Double>) {
    if (!Settings.data.healthReadEnabled) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var sleep by remember { mutableStateOf<Map<LocalDate, Double>?>(null) }

    suspend fun load() {
        sleep = runCatching { HealthSync.sleepHours(context, 90) }.getOrDefault(emptyMap())
        loaded = true
    }
    LaunchedEffect(Unit) { load() }
    val insight: SleepInsight? = remember(sleep, dailyKcal) { sleep?.let { SleepAnalysis.compare(it, dailyKcal) } }

    CardColumn(spacing = 10) {
        SectionHeader("Schlaf und Essen", Icons.Filled.Bed)
        val i = insight
        if (i != null) {
            val more = i.difference >= 0
            Text(
                buildAnnotatedString {
                    append("Nach kurzen Nächten (unter 6.5 h) isst du im Schnitt ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${abs(i.difference).fmt(0)} kcal ${if (more) "mehr" else "weniger"}") }
                    append(" als nach erholsamen (ab 7 h).")
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Vergleich aus ${i.shortNights} kurzen und ${i.normalNights} erholsamen Nächten.", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
        } else if (loaded) {
            Text(
                "Noch zu wenig Daten (je mindestens 3 kurze und 3 erholsame Nächte mit erfassten Mahlzeiten). Falls nichts erscheint, gib die Schlafdaten in Health Connect frei.",
                style = MaterialTheme.typography.bodyMedium, color = Tok.secondary,
            )
            OutlinedButton(onClick = { scope.launch { runCatching { HealthSync.connect(context) }; load() } }) { Text("Schlafdaten freigeben") }
        } else {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
    }
}

// ---- Weekly report --------------------------------------------------------------------------------------------------

@Composable
fun WeeklyReportCard() {
    val nav = LocalNav.current
    Card(Modifier.clip(RoundedCornerShape(22.dp)).clickable { nav.push { WeeklyReportScreen() } }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Brand.areaStats.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.FindInPage, null, tint = Brand.areaStats, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Wochenbericht", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Rückblick auf die letzte Woche", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Tok.tertiary)
        }
    }
}

@Composable
fun WeeklyReportScreen() {
    var weeksBack by rememberSaveable { mutableIntStateOf(0) }
    val (start, end) = WeeklyReport.lastFullWeek(LocalDate.now().minusDays(7L * weeksBack))
    val data = Store.data
    val s = Settings.data
    val report = remember(data, s, start) { WeeklyReport.build(s.goals, s.waterGoalMl, start, end, data) }

    AreaScreen("Wochenbericht", Brand.areaStats) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { weeksBack += 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Brand.areaStats) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Woche ${start.get(WeekFields.ISO.weekOfWeekBasedYear())}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${Fmt.date(start)} – ${Fmt.date(end.minusDays(1))}", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
            }
            IconButton(onClick = { weeksBack = maxOf(0, weeksBack - 1) }, enabled = weeksBack > 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = if (weeksBack > 0) Brand.areaStats else Tok.tertiary)
            }
        }

        CardColumn {
            Text(report.headline, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            BarChart(
                bars = report.days.map { d ->
                    BarPoint(
                        d.totals.calories,
                        if (d.totals.calories > report.goals.calories * 1.1) Brand.over else Brand.areaStats,
                        if (d.logged) 1f else 0.25f,
                        Fmt.weekdayShort(d.date),
                    )
                },
                rule = report.goals.calories,
                height = 170.dp,
                corner = 0.dp,
            )
        }

        val highlights = report.highlights
        if (highlights.isNotEmpty()) {
            CardColumn(spacing = 10) {
                SectionHeader("Auffälligkeiten", Icons.Filled.AutoAwesome)
                highlights.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(Brand.areaStats))
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
