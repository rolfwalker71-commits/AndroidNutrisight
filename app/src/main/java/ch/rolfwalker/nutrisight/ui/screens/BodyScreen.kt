package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthEast
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.HealthState
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.WeightEntry
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.health.HealthSync
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.Illustration
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.SectionHeader
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.screens.body.AddWeightSheet
import ch.rolfwalker.nutrisight.ui.screens.stats.AreaScreen
import ch.rolfwalker.nutrisight.ui.screens.stats.CardColumn
import ch.rolfwalker.nutrisight.ui.screens.stats.LineChart
import ch.rolfwalker.nutrisight.ui.screens.stats.MiniStat
import ch.rolfwalker.nutrisight.ui.screens.stats.Segmented
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow

/** Körper tab (BodyView.swift): weight, trend, BMI/target, Health Connect body data, measurements. */
@Composable
fun BodyScreen() {
    val context = LocalContext.current
    val settings = Settings.data
    // Newest first, like the iOS query.
    val entries = remember(Store.data) { Store.data.weights.sortedByDescending { it.date } }
    var adding by remember { mutableStateOf(false) }
    var range by rememberSaveable { mutableIntStateOf(90) }

    LaunchedEffect(Unit) { if (settings.healthReadEnabled) runCatching { HealthSync.refreshToday(context) } }

    val since = Fmt.zdt(System.currentTimeMillis()).minusDays(range.toLong()).toInstant().toEpochMilli()
    val chartEntries = entries.filter { it.date >= since }.sortedBy { it.date }

    AreaScreen("Körper", Brand.areaBody, actions = {
        IconButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, "Gewicht erfassen", tint = Brand.areaBody) }
    }) {
        if (entries.isEmpty()) EmptyWeightCard { adding = true } else WeightSummary(entries)
        if (chartEntries.size >= 2) ChartCard(chartEntries, settings.targetWeightKg, range) { range = it }
        HealthCard()
        if (entries.isNotEmpty()) HistoryCard(entries)
    }

    if (adding) AddWeightSheet(onDismiss = { adding = false })
}

// ---- Cards ----------------------------------------------------------------------------------------------------------

@Composable
private fun EmptyWeightCard(onAdd: () -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Illustration(IllustrationKind.scale, 150.dp)
            Text("Noch kein Gewicht erfasst", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Trage dein aktuelles Gewicht ein oder hole es aus Health Connect – dein Verlauf entsteht automatisch.",
                style = MaterialTheme.typography.bodyMedium, color = Tok.secondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Button(onClick = onAdd, modifier = Modifier.padding(top = 4.dp), colors = ButtonDefaults.buttonColors(containerColor = Brand.areaBody)) {
                Text("Gewicht erfassen", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WeightSummary(entries: List<WeightEntry>) {
    val s = Settings.data
    val latest = entries.firstOrNull()
    val change = change(entries, 30)
    val bmi = bmi(latest?.kg ?: s.weightKg, s.heightCm)
    CardColumn(spacing = 14) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(latest?.kg?.fmt(1) ?: "–", fontSize = 46.sp, fontWeight = FontWeight.Bold)
            Text(" kg", style = MaterialTheme.typography.titleLarge, color = Tok.secondary, modifier = Modifier.padding(bottom = 8.dp))
            Spacer(Modifier.weight(1f))
            if (change != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                    val icon = if (change > 0.05) Icons.Filled.NorthEast else if (change < -0.05) Icons.Filled.SouthEast else Icons.Filled.DragHandle
                    Icon(icon, null, tint = Tok.secondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${if (change >= 0) "+" else ""}${change.fmt(1)} kg / 30 T", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = Tok.secondary)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (bmi != null) MiniStat("BMI", bmi.fmt(1), bmiLabel(bmi), Modifier.weight(1f))
            val target = s.targetWeightKg
            if (target != null && latest != null) {
                val diff = latest.kg - target
                MiniStat(
                    "Zielgewicht", "${target.fmt(1)} kg",
                    if (diff == 0.0) "erreicht" else "${abs(diff).fmt(1)} kg ${if (diff > 0) "darüber" else "darunter"}",
                    Modifier.weight(1f),
                )
            }
            s.heightCm?.let { MiniStat("Grösse", "${it.fmt(0)} cm", null, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ChartCard(points: List<WeightEntry>, target: Double?, range: Int, onRange: (Int) -> Unit) {
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SectionHeader("Verlauf", Icons.AutoMirrored.Filled.ShowChart) }
            Segmented(listOf(30 to "30 T", 90 to "90 T", 365 to "1 J"), range, onRange, Modifier.width(190.dp))
        }
        LineChart(points.map { it.date to it.kg }, Brand.accent, rule = target, ruleColor = Brand.carbs, height = 180.dp, pointRadius = 2.8.dp)
    }
}

@Composable
private fun HealthCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Settings.data
    var connecting by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val available = remember { runCatching { HealthSync.isAvailable(context) }.getOrDefault(false) }

    CardColumn {
        SectionHeader("Health Connect", Icons.Filled.Favorite)
        if (!available) {
            Text("Health Connect ist auf diesem Gerät nicht verfügbar.", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
        } else if (s.healthReadEnabled) {
            val active = HealthState.todayActiveKcal
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat(
                    "Aktivkalorien heute", "${active.fmt(0)} kcal",
                    if (s.activityBonusEnabled) "+${(active * s.activityBonusPercent / 100).fmt(0)} im Budget" else null,
                    Modifier.weight(1f),
                )
                MiniStat("Schritte heute", HealthState.todaySteps.fmt(0), null, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat("Grundumsatz heute", "${HealthState.todayBasalKcal.fmt(0)} kcal", null, Modifier.weight(1f))
                MiniStat("Workouts, 7 Tage", "${HealthState.workoutsLast7Days}", null, Modifier.weight(1f))
            }
            val hr = HealthState.restingHeartRate
            val fat = HealthState.bodyFatPercent
            if (hr != null || fat != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (hr != null) MiniStat("Ruhepuls", "${hr.fmt(0)} /min", null, Modifier.weight(1f))
                    if (fat != null) MiniStat("Körperfett", "${fat.fmt(1)} %", null, Modifier.weight(1f))
                }
            }
            OutlinedButton(
                onClick = {
                    importing = true
                    scope.launch {
                        runCatching { HealthSync.importWeights(context, 365) }
                        runCatching { HealthSync.refreshToday(context) }
                        importing = false
                    }
                },
                enabled = !importing,
            ) {
                if (importing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.Sync, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Gewichte aus Health Connect aktualisieren")
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Illustration(IllustrationKind.heart, 96.dp)
                Text(
                    "Verbinde Health Connect, damit Gewicht, Körperdaten und Aktivität automatisch übernommen werden und deine Mahlzeiten dort erscheinen.",
                    style = MaterialTheme.typography.bodyMedium, color = Tok.secondary,
                )
            }
            Button(
                onClick = {
                    connecting = true
                    scope.launch { runCatching { HealthSync.connect(context) }; connecting = false }
                },
                enabled = !connecting,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Tok.pink),
            ) {
                if (connecting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                else {
                    Icon(Icons.Filled.Favorite, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mit Health Connect verbinden")
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryCard(entries: List<WeightEntry>) {
    CardColumn(spacing = 8) {
        SectionHeader("Messungen", Icons.AutoMirrored.Filled.List)
        entries.take(12).forEach { entry ->
            var menu by remember(entry.id) { mutableStateOf(false) }
            Box {
                Row(
                    Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { menu = true }).padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(Fmt.date(entry.date), style = MaterialTheme.typography.bodyMedium)
                    if (entry.fromHealth) Icon(Icons.Filled.Favorite, null, tint = Tok.pink, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.weight(1f))
                    Text("${entry.kg.fmt(1)} kg", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Löschen", color = Tok.red) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Tok.red) },
                        onClick = { menu = false; Store.deleteWeight(entry.id) },
                    )
                }
            }
        }
        Text("Gedrückt halten zum Löschen.", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
    }
}

// ---- Calculation ----------------------------------------------------------------------------------------------------

/** Change of the latest weight against the newest value at least [days] days old (or the oldest). */
private fun change(entries: List<WeightEntry>, days: Int): Double? {
    val latest = entries.firstOrNull() ?: return null
    val since = Fmt.zdt(System.currentTimeMillis()).minusDays(days.toLong()).toInstant().toEpochMilli()
    val reference = entries.firstOrNull { it.date <= since } ?: entries.last()
    if (reference.id == latest.id) return null
    return latest.kg - reference.kg
}

private fun bmi(kg: Double?, heightCm: Double?): Double? {
    if (kg == null || heightCm == null || heightCm <= 50) return null
    return kg / (heightCm / 100).pow(2)
}

private fun bmiLabel(bmi: Double): String = when {
    bmi < 18.5 -> "Untergewicht"
    bmi < 25 -> "Normalbereich"
    bmi < 30 -> "Übergewicht"
    else -> "Adipositas"
}
