package ch.rolfwalker.nutrisight.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import ch.rolfwalker.nutrisight.core.ActivityLevel
import ch.rolfwalker.nutrisight.core.FastingPlan
import ch.rolfwalker.nutrisight.core.GoalMode
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Sex
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.services.FastingService
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.ToggleRow
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ui.ValueRow
import kotlin.math.roundToInt

/** Runs [block] when [key] changes (not on first composition) – SwiftUI `.onChange(of:)`. */
@Composable
fun <T> OnChange(key: T, block: suspend (old: T, new: T) -> Unit) {
    var previous by remember { mutableStateOf(key) }
    LaunchedEffect(key) {
        val old = previous
        previous = key
        if (old != key) block(old, key)
    }
}

/**
 * Side effects of changed settings (the `.onChange` modifiers of SettingsView): goals recalculation, fasting
 * stop/plan, notification permission for reminders and the weekly report. Scheduling of reminders and the report
 * is done by the notification module through its SyncHook.
 */
@Composable
fun SettingsObserver() {
    val ctx = LocalContext.current
    val d = Settings.data
    val askNotifications = rememberNotificationPermission()
    LaunchedEffect(d) { Settings.recalculateGoalsIfNeeded() }
    OnChange(d.fastingEnabled) { _, enabled -> if (!enabled) FastingService.stopEverything(ctx) }
    val planKey = "${d.fastingEnabled}-${d.fastingWindowEnabled}-${d.fastingGoalHours}-${d.fastingWindowStartMinutes}"
    OnChange(planKey) { _, _ ->
        val s = Settings.data
        val plan = if (s.fastingEnabled && s.fastingWindowEnabled) FastingPlan(s.fastingGoalHours, s.fastingWindowStartMinutes) else null
        if (plan != null) askNotifications()
        FastingService.schedulePlan(ctx, plan)
    }
    OnChange(d.weeklyReportEnabled) { _, enabled -> if (enabled) askNotifications() }
    OnChange(d.reminders) { _, new -> if (new.any { it.enabled }) askNotifications() }
}

/** «Profil und Ziele»: profile and daily goals (profileSection + goalsSection). */
@Composable
fun ProfilePage() {
    SettingsObserver()
    val d = Settings.data
    val canCalc = Settings.canCalculateGoals
    ListScreen("Profil und Ziele") {
        item {
            IconSection("Profil", Icons.Filled.Person, Brand.accent, footer = "${d.activity.hint}. Das Gewicht pflegst du im Tab «Körper».") {
                PickerRow("Geschlecht", listOf<Pair<Sex?, String>>(null to "Nicht gesetzt") + Sex.entries.map { it to it.label }, d.sex) { v ->
                    Settings.update { it.copy(sex = v) }
                }
                RowDivider()
                NumberRow("Geburtsjahr", d.birthYear?.toDouble(), "1990", decimal = false) { v -> Settings.update { it.copy(birthYear = v?.roundToInt()) } }
                RowDivider()
                NumberRow("Grösse", d.heightCm, "175", "cm") { v -> Settings.update { it.copy(heightCm = v) } }
                RowDivider()
                ValueRow("Gewicht", d.weightKg?.let { "${it.fmt(1)} kg" } ?: "–")
                RowDivider()
                NumberRow("Zielgewicht", d.targetWeightKg, "optional", "kg") { v -> Settings.update { it.copy(targetWeightKg = v) } }
                RowDivider()
                NumberRow("Tellerdurchmesser", d.plateDiameterCm, "optional", "cm") { v -> Settings.update { it.copy(plateDiameterCm = v) } }
                RowDivider()
                PickerRow("Aktivität", ActivityLevel.entries.map { it to it.label }, d.activity) { v -> Settings.update { it.copy(activity = v) } }
                RowDivider()
                PickerRow("Ziel", GoalMode.entries.map { it to it.label }, d.goalMode) { v -> Settings.update { it.copy(goalMode = v) } }
            }
        }
        item {
            val footer = (if (canCalc) "Berechnung nach Mifflin-St Jeor aus deinen Körperdaten und dem gewählten Ziel."
            else "Trage Geschlecht, Geburtsjahr, Grösse und Gewicht ein, um die Ziele automatisch zu berechnen.") +
                " Das Wochenbudget (Montag bis Sonntag) ist 7 × das Kalorienziel. Mit «Tagesbudget aus Wochenrest» verteilt die App das, was von der Woche übrig ist, gleichmässig auf die verbleibenden Tage (70 bis 130 % des Tagesziels). So gleicht sich ein verpasster Tag bis Sonntag aus."
            IconSection("Tagesziele", Icons.Filled.TrackChanges, Brand.carbs, footer = footer) {
                ToggleRow("Tagesbudget aus Wochenrest", d.dynamicDailyBudget) { v -> Settings.update { it.copy(dynamicDailyBudget = v) } }
                RowDivider()
                ToggleRow("Ziele automatisch berechnen", d.autoGoals, enabled = canCalc) { v -> Settings.update { it.copy(autoGoals = v) } }
                val kinds = NutrientKind.entries.filter { it !in NutrientKind.extended }
                for (kind in kinds) {
                    RowDivider()
                    if (d.autoGoals && canCalc) {
                        ValueRow(kind.label, "${d.goals[kind].fmt(kind.digits)} ${kind.unit}")
                    } else {
                        NumberRow(kind.label, d.goals[kind], "0", kind.unit, unitWidth = 32.dp) { v ->
                            Settings.update { it.copy(goals = it.goals.with(kind, maxOf(v ?: 0.0, 0.0))) }
                        }
                    }
                }
                RowDivider()
                NumberRow("Wasser", d.waterGoalMl, "2500", "ml", decimal = false) { v -> v?.let { ml -> Settings.update { it.copy(waterGoalMl = ml) } } }
            }
        }
    }
}
