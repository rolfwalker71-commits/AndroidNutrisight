package ch.rolfwalker.nutrisight.ui.screens.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.FastingEngine
import ch.rolfwalker.nutrisight.core.FastingRecord
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.services.FastingService
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.EmptyStateView
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.SectionHeader
import ch.rolfwalker.nutrisight.ui.Tok
import java.time.LocalDate
import kotlin.math.abs

private const val HOUR = FastingEngine.HOUR

private fun hours(r: FastingRecord) = (r.end - r.start) / HOUR.toDouble()
private fun completed(r: FastingRecord) = hours(r) >= r.goalHours * 0.98

/** Summary of the fasting history (FastingSummary in Insights.swift). */
internal data class FastingSummary(val count: Int, val completed: Int, val averageHours: Double, val longestHours: Double, val streak: Int) {
    val successRate: Double get() = if (count > 0) completed.toDouble() / count else 0.0

    companion object {
        fun make(records: List<FastingRecord>): FastingSummary? {
            if (records.isEmpty()) return null
            val h = records.map(::hours)
            var streak = 0
            for (r in records.sortedByDescending { it.end }) { if (!completed(r)) break; streak++ }
            return FastingSummary(records.size, records.count(::completed), h.average(), h.max(), streak)
        }
    }
}

/** Intake on days after a reached goal vs. after a fast ended early (FastingAnalysis in Insights.swift). */
internal data class FastingIntakeInsight(val afterGoalIntake: Double, val otherIntake: Double, val afterGoalDays: Int, val otherDays: Int) {
    val difference: Double get() = afterGoalIntake - otherIntake

    companion object {
        fun compare(records: List<FastingRecord>, dailyKcal: Map<LocalDate, Double>): FastingIntakeInsight? {
            val reached = ArrayList<Double>(); val other = ArrayList<Double>()
            for (r in records) {
                val kcal = dailyKcal[Days.of(r.end)] ?: continue
                if (kcal <= 300) continue
                if (completed(r)) reached += kcal else other += kcal
            }
            if (reached.size < 3 || other.size < 3) return null
            return FastingIntakeInsight(reached.average(), other.average(), reached.size, other.size)
        }
    }
}

/** History of fasting phases: streak, rate, chart, list, add past phase and evaluation (FastingHistoryView.swift). */
@Composable
fun FastingHistoryScreen() {
    var adding by remember { mutableStateOf(false) }
    val records = Store.fastingRecords.sortedByDescending { it.start }
    val summary = FastingSummary.make(records)
    Screen("Fasten-Verlauf", actions = { IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, "Nachtragen") } }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (summary != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Tile("Serie", "${summary.streak}", if (summary.streak == 1) "Phase in Folge" else "Phasen in Folge", Icons.Filled.LocalFireDepartment, Brand.carbs, Modifier.weight(1f))
                            Tile("Geschafft", "${(summary.successRate * 100).toInt()} %", "${summary.completed} von ${summary.count}", Icons.Filled.Verified, Brand.accent, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Tile("Ø Dauer", "${summary.averageHours.fmt(1)} h", "pro Phase", Icons.Filled.Timer, Brand.areaStats, Modifier.weight(1f))
                            Tile("Längste", "${summary.longestHours.fmt(1)} h", "bisher", Icons.Filled.EmojiEvents, Brand.areaBody, Modifier.weight(1f))
                        }
                    }
                }
                item { Chart(records) }
                item { Insight(records) }
            } else {
                item {
                    Card { EmptyStateView(IllustrationKind.chart, "Noch kein Verlauf", "Sobald du eine Fastenphase beendest, erscheint sie hier.") }
                }
            }
            item { PhaseList(records) }
        }
    }

    if (adding) AddPastFastDialog(Settings.data.fastingGoalHours) { adding = false }
}

@Composable
private fun Tile(title: String, value: String, sub: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Box(modifier) {
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(sub, style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
            }
        }
    }
}

@Composable
private fun Chart(records: List<FastingRecord>) {
    val recent = records.take(14).reversed()
    val goal = recent.lastOrNull()?.goalHours
    val maxH = maxOf(recent.maxOfOrNull(::hours) ?: 0.0, (goal ?: 0).toDouble(), 1.0) * 1.1
    val gridColor = Tok.secondary
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader("Dauer der letzten Phasen", Icons.Filled.BarChart)
            Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                val n = recent.size.coerceAtLeast(1)
                val slot = size.width / n
                val barW = slot * 0.6f
                recent.forEachIndexed { i, r ->
                    val h = (hours(r) / maxH * size.height).toFloat()
                    val x = i * slot + (slot - barW) / 2
                    val c = if (completed(r)) Brand.areaStats else Brand.carbs
                    drawRoundRect(
                        Brush.verticalGradient(listOf(c.copy(alpha = 0.85f), c), startY = size.height - h, endY = size.height),
                        Offset(x, size.height - h), Size(barW, h), CornerRadius(4.dp.toPx()),
                    )
                }
                if (goal != null) {
                    val y = (size.height - goal / maxH * size.height).toFloat()
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                recent.forEach { r ->
                    Text(Fmt.dayMonth(r.end), style = MaterialTheme.typography.labelSmall, color = Tok.secondary, maxLines = 1, softWrap = false,
                        modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = if (recent.size > 7) MaterialTheme.typography.labelSmall.fontSize * 0.75f else MaterialTheme.typography.labelSmall.fontSize)
                }
            }
        }
    }
}

@Composable
private fun Insight(records: List<FastingRecord>) {
    val since = LocalDate.now().minusDays(120)
    val dailyKcal = Store.meals(since, LocalDate.now().plusDays(1)).groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.totals.calories } }
    val i = FastingIntakeInsight.compare(records, dailyKcal) ?: return
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader("Fasten und Essen", Icons.Filled.AutoAwesome)
            Text(buildAnnotatedString {
                append("Nach geschafften Fastenphasen isst du im Schnitt ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("${abs(i.difference).fmt(0)} kcal ${if (i.difference >= 0) "mehr" else "weniger"}") }
                append(" als nach vorzeitig beendeten.")
            }, style = MaterialTheme.typography.bodyMedium)
            Text("Vergleich aus ${i.afterGoalDays} und ${i.otherDays} Tagen.", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhaseList(records: List<FastingRecord>) {
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeader("Phasen", Icons.AutoMirrored.Filled.List)
            if (records.isEmpty()) Text("Keine Einträge.", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
            for (r in records.take(40)) {
                androidx.compose.runtime.key(r.id) {
                    var menu by remember { mutableStateOf(false) }
                    val done = completed(r)
                    Box {
                        Row(
                            Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { menu = true }).padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(if (done) Icons.Filled.CheckCircle else Icons.Filled.Timelapse, null, tint = if (done) Brand.accent else Brand.carbs, modifier = Modifier.size(22.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text("${FastingEngine.clock(r.end - r.start)} h  ·  Ziel ${r.goalHours} h", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("${Fmt.dateTime(r.start)} → ${Fmt.time(r.end)}", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
                            }
                        }
                        DropdownMenu(menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem({ Text("Löschen", color = Brand.over) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Brand.over) },
                                onClick = { menu = false; Store.deleteFastingRecord(r.id) })
                        }
                    }
                }
            }
            if (records.isNotEmpty()) Text("Gedrückt halten zum Löschen.", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
        }
    }
}

/** Add a past fasting phase (AddPastFastSheet): start, then end. */
@Composable
private fun AddPastFastDialog(goal: Int, onClose: () -> Unit) {
    val now = remember { System.currentTimeMillis() }
    var start by remember { mutableStateOf<Long?>(null) }
    if (start == null) {
        DateTimeDialog(
            title = "Fastenphase nachtragen – Begonnen",
            initial = now - 17 * HOUR,
            min = now - 365 * 24 * HOUR,
            max = now,
            confirm = "Weiter",
            onDismiss = onClose,
            onConfirm = { start = it },
        )
    } else {
        val s = start!!
        DateTimeDialog(
            title = "Fastenphase nachtragen – Beendet",
            initial = maxOf(now, s),
            min = s,
            max = now,
            footer = "Begonnen ${Fmt.dateTime(s)}",
            onDismiss = onClose,
            onConfirm = { end ->
                FastingService.addPast(s, end, goal)
                onClose()
            },
        )
    }
}
