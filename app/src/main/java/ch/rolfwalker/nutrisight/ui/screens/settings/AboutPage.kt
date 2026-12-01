package ch.rolfwalker.nutrisight.ui.screens.settings

import androidx.compose.runtime.Composable
import ch.rolfwalker.nutrisight.BuildConfig
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.data.SwissFoodDB
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.ValueRow
import ch.rolfwalker.nutrisight.ui.screens.UpdateSection

/** «Über NutriSight» (aboutSection) plus the in-app update of the Android port. */
@Composable
fun AboutPage() {
    SettingsObserver()
    ListScreen("Über NutriSight") {
        item {
            IconSection(
                footer = "NutriSight – Nährwerte sind KI-Schätzungen und ersetzen keine medizinische oder ernährungstherapeutische Beratung.\n\n" +
                    "Quellen: ${SwissFoodDB.attribution} (opendata.swiss). Produktdaten von Open Food Facts (ODbL).",
            ) {
                ValueRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                RowDivider()
                ListRow("Einführung erneut anzeigen", titleColor = Tok.accent, onClick = { Settings.update { it.copy(onboardingDone = false) } })
            }
        }
        item { UpdateSection() }
    }
}
