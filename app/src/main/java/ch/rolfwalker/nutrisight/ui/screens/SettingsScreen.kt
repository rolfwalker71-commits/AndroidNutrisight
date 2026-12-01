package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.section
import ch.rolfwalker.nutrisight.ui.screens.settings.AIPage
import ch.rolfwalker.nutrisight.ui.screens.settings.AboutPage
import ch.rolfwalker.nutrisight.ui.screens.settings.BrandMark
import ch.rolfwalker.nutrisight.ui.screens.settings.DataPage
import ch.rolfwalker.nutrisight.ui.screens.settings.FastingPage
import ch.rolfwalker.nutrisight.ui.screens.settings.HealthPage
import ch.rolfwalker.nutrisight.ui.screens.settings.IconBadge
import ch.rolfwalker.nutrisight.ui.screens.settings.ProfilePage
import ch.rolfwalker.nutrisight.ui.screens.settings.SettingsObserver

/** Settings (SettingsView.swift): brand header and links to the sub pages. */
@Composable
fun SettingsScreen() {
    val nav = LocalNav.current
    val d = Settings.data
    SettingsObserver()

    val profileSummary = "Tagesziel ${d.goals.calories.fmt(0)} kcal"
    val aiSummary = if (OpenAIKey.hasKey) "Key gespeichert, ${d.model}" else "Key fehlt"
    val healthSummary = if (d.healthReadEnabled) "Health Connect verbunden" else "Health Connect, Erinnerungen, Widgets"
    val fastingSummary = if (!d.fastingEnabled) "Ausgeschaltet" else "${d.fastingGoalHours}:${24 - d.fastingGoalHours} eingeschaltet"

    ListScreen("Einstellungen") {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BrandMark(58.dp)
                Column {
                    Text("NutriSight", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Essen erfassen. Einfach per Foto.", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
                }
            }
        }
        section {
            PageLink(SettingsPage.profile, Icons.Filled.Person, Brand.accent, profileSummary) { nav.push { ProfilePage() } }
            RowDivider(58.dp)
            PageLink(SettingsPage.ai, Icons.Filled.AutoAwesome, Brand.fat, aiSummary) { nav.push { AIPage() } }
            RowDivider(58.dp)
            PageLink(SettingsPage.fasting, Icons.Filled.Timer, Brand.areaStats, fastingSummary) { nav.push { FastingPage() } }
            RowDivider(58.dp)
            PageLink(SettingsPage.health, Icons.Filled.Favorite, Tok.pink, healthSummary) { nav.push { HealthPage() } }
            RowDivider(58.dp)
            PageLink(SettingsPage.storage, Icons.Filled.Storage, Brand.protein, "Sicherung, Export, Sicherungsordner") { nav.push { DataPage() } }
            RowDivider(58.dp)
            PageLink(SettingsPage.about, Icons.Filled.Info, Tok.gray, "Version und Quellen") { nav.push { AboutPage() } }
        }
    }
}

/** Sub pages of the settings (SettingsView.SettingsPage). */
enum class SettingsPage(val title: String) {
    profile("Profil und Ziele"),
    ai("KI und Kosten"),
    fasting("Intervallfasten"),
    health("Health und Erinnerungen"),
    storage("Daten und Sicherung"),
    about("Über NutriSight"),
}

@Composable
private fun PageLink(page: SettingsPage, icon: ImageVector, color: Color, subtitle: String, onClick: () -> Unit) {
    ListRow(
        page.title,
        leading = { IconBadge(icon, color, 30.dp) },
        trailing = null,
        chevron = true,
        onClick = onClick,
        subtitle = subtitle,
    )
}
