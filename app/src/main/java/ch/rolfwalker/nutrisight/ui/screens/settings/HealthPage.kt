package ch.rolfwalker.nutrisight.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.health.HealthConnect
import ch.rolfwalker.nutrisight.health.HealthModule
import ch.rolfwalker.nutrisight.health.HealthSync
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.ToggleRow
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.icon
import kotlinx.coroutines.launch

/** «Health und Erinnerungen» (healthSection, remindersSection, widgetsSection). */
@Composable
fun HealthPage() {
    SettingsObserver()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val d = Settings.data
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val available = remember(tick) { HealthConnect.isAvailable(ctx) }
    val installable = remember(tick) { HealthConnect.needsInstall(ctx) }
    var connecting by remember { mutableStateOf(false) }
    var reloading by remember { mutableStateOf(false) }

    /** Turning a switch on asks for the missing Health Connect permissions first. */
    fun enable(read: Boolean, on: Boolean) {
        if (!on) {
            Settings.update { if (read) it.copy(healthReadEnabled = false, activityBonusEnabled = false) else it.copy(healthWriteEnabled = false) }
            HealthModule.scheduleBackground(ctx)
            return
        }
        scope.launch {
            val needed = if (read) HealthConnect.readPermissions else HealthConnect.writePermissions
            val granted = HealthConnect.requestPermissions(ctx)
            if (granted.any { it in needed }) {
                Settings.update { if (read) it.copy(healthReadEnabled = true) else it.copy(healthWriteEnabled = true) }
                HealthModule.scheduleBackground(ctx)
                if (read) HealthSync.refreshToday(ctx)
            }
        }
    }

    ListScreen("Health und Erinnerungen") {
        item {
            IconSection(
                "Health Connect", Icons.Filled.Favorite, Brand.areaBody,
                footer = "Die Berechtigungen für einzelne Datentypen verwaltest du in Health Connect unter «App-Berechtigungen». Aktivität wird nur zum Teil angerechnet, da Schätzungen ungenau sind.",
            ) {
                when {
                    !available -> {
                        TextRow("Health Connect ist auf diesem Gerät nicht verfügbar.", color = Tok.secondary)
                        if (installable) {
                            RowDivider()
                            ActionRow(Icons.Filled.Download, "Health Connect installieren") { HealthConnect.openInstall(ctx) }
                        }
                    }
                    !d.healthReadEnabled && !d.healthWriteEnabled ->
                        ActionRow(Icons.Filled.Favorite, "Mit Health Connect verbinden", color = Tok.pink, busy = connecting) {
                            connecting = true
                            scope.launch { HealthSync.connect(ctx); connecting = false }
                        }
                    else -> {
                        ToggleRow("Aus Health Connect lesen (Gewicht, Aktivität)", d.healthReadEnabled) { enable(true, it) }
                        RowDivider()
                        ToggleRow("Mahlzeiten & Wasser nach Health Connect schreiben", d.healthWriteEnabled) { enable(false, it) }
                        RowDivider()
                        ToggleRow("Aktivität zum Tagesbudget addieren", d.activityBonusEnabled, enabled = d.healthReadEnabled) { v ->
                            Settings.update { it.copy(activityBonusEnabled = v) }
                        }
                        if (d.activityBonusEnabled) {
                            RowDivider()
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text("Anteil der Aktivkalorien: ${d.activityBonusPercent.toInt()} %", style = MaterialTheme.typography.bodyLarge)
                                Slider(
                                    value = d.activityBonusPercent.toFloat(), valueRange = 0f..100f, steps = 19,
                                    onValueChange = { v -> Settings.update { it.copy(activityBonusPercent = (Math.round(v / 5f) * 5).toDouble()) } },
                                )
                            }
                        }
                        RowDivider()
                        ActionRow(null, "Profil & Gewichte neu aus Health Connect laden", busy = reloading) {
                            reloading = true
                            scope.launch {
                                HealthSync.importProfile(ctx)
                                HealthSync.importWeights(ctx, 365)
                                reloading = false
                            }
                        }
                        RowDivider()
                        ActionRow(Icons.Filled.Settings, "Berechtigungen in Health Connect") { HealthConnect.openSettings(ctx) }
                    }
                }
                ch.rolfwalker.nutrisight.core.HealthState.lastError?.let {
                    RowDivider()
                    TextRow(it, color = Brand.over)
                }
            }
        }
        item {
            IconSection("Erinnerungen", Icons.Filled.Notifications, Brand.breakfast, footer = "Tägliche Hinweise, damit du das Erfassen nicht vergisst.") {
                d.reminders.forEachIndexed { i, r ->
                    if (i > 0) RowDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(r.mealType.icon(), null, tint = Brand.color(r.mealType), modifier = Modifier.size(22.dp))
                        Text(r.mealType.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        TimeButton(r.hour * 60 + r.minute, enabled = r.enabled) { m ->
                            Settings.update { s -> s.copy(reminders = s.reminders.mapIndexed { j, x -> if (j == i) x.copy(hour = m / 60, minute = m % 60) else x }) }
                        }
                        Switch(r.enabled, { on ->
                            Settings.update { s -> s.copy(reminders = s.reminders.mapIndexed { j, x -> if (j == i) x.copy(enabled = on) else x }) }
                        })
                    }
                }
                RowDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.Summarize, null, tint = Brand.areaStats, modifier = Modifier.size(22.dp))
                    Text("Wochenbericht am Sonntag", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(d.weeklyReportEnabled, { on -> Settings.update { it.copy(weeklyReportEnabled = on) } })
                }
            }
        }
        item {
            IconSection("Widgets", Icons.Filled.Widgets, Brand.protein) {
                TextRow(
                    "Halte eine freie Stelle auf dem Startbildschirm gedrückt, tippe auf «Widgets» und wähle NutriSight – Kalorienring, Makros, Wasser und Fasten gibt es in mehreren Grössen.",
                    icon = Icons.Filled.Widgets, iconTint = Brand.protein,
                )
            }
        }
    }
}
