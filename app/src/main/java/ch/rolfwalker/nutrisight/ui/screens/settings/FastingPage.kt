package ch.rolfwalker.nutrisight.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.runtime.Composable
import ch.rolfwalker.nutrisight.core.FastingEngine
import ch.rolfwalker.nutrisight.core.FastingPlan
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.ToggleRow
import ch.rolfwalker.nutrisight.ui.ValueRow

/** «Intervallfasten» (fastingSection). Stopping and the daily plan are handled by [SettingsObserver]. */
@Composable
fun FastingPage() {
    SettingsObserver()
    val d = Settings.data
    ListScreen("Intervallfasten") {
        item {
            IconSection(
                "Intervallfasten", Icons.Filled.Timer, Brand.areaStats,
                footer = "Ein: «Heute» zeigt die Fasten-Karte mit Start und Ende. Aus: Karte, laufende Benachrichtigung und Erinnerungen verschwinden, ein laufendes Fasten wird dabei beendet und im Verlauf gespeichert. Gestartet und beendet wird das Fasten auf «Heute», im Widget oder über die Schnelleinstellung. Die Karte zeigt die Fastenphase und das Essfenster, auch als laufende Benachrichtigung auf dem Sperrbildschirm. Mit festem Plan erinnert dich NutriSight täglich: Essfenster öffnet, schliesst in 30 Minuten, Zeit zu fasten.",
            ) {
                ToggleRow("Intervallfasten verwenden", d.fastingEnabled) { v -> Settings.update { it.copy(fastingEnabled = v) } }
                if (d.fastingEnabled) {
                    RowDivider()
                    PickerRow("Fastenziel", FastingEngine.allowedGoals.map { it to "$it:${24 - it}  ($it h fasten)" }, d.fastingGoalHours) { v ->
                        Settings.update { it.copy(fastingGoalHours = v) }
                    }
                    RowDivider()
                    ToggleRow("Fester Essfenster-Plan", d.fastingWindowEnabled) { v -> Settings.update { it.copy(fastingWindowEnabled = v) } }
                    if (d.fastingWindowEnabled) {
                        RowDivider()
                        ListRow("Essfenster ab", trailing = {
                            TimeButton(d.fastingWindowStartMinutes) { m -> Settings.update { it.copy(fastingWindowStartMinutes = m) } }
                        })
                        val plan = FastingPlan(d.fastingGoalHours, d.fastingWindowStartMinutes)
                        RowDivider()
                        ValueRow("Essfenster", plan.windowText)
                        RowDivider()
                        ValueRow("Fasten ab", plan.fastStartText)
                    }
                }
            }
        }
    }
}
