package ch.rolfwalker.nutrisight.ui.screens.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.core.FastingMilestone
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.SectionHeader
import ch.rolfwalker.nutrisight.ui.Tok

/** Short guide to intermittent fasting: process, stages and hints (FastingGuideView.swift). */
@Composable
fun FastingGuideScreen() = Screen("Anleitung Fasten") { pad ->
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader("Dein Tag bei 16:8", Icons.Filled.WbSunny)
                    FastingDayBar()
                    Text("Meist fällt ein Teil des Fastens auf die Nacht – so ist es leichter durchzuhalten.", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
                }
            }
        }
        item {
            Block("So funktioniert es", Icons.Filled.Timer, Brand.areaStats, listOf(
                "Du wählst ein Ziel, zum Beispiel 16:8. Das heisst 16 Stunden fasten und 8 Stunden Essfenster.",
                "Starte die Fastenphase nach der letzten Mahlzeit – in der App, über das Widget oder die Schnelleinstellung.",
                "Eine erfasste Mahlzeit beendet das Fasten automatisch. Danach läuft das Essfenster.",
                "Mit festem Essfenster-Plan erinnert dich NutriSight täglich, wann es öffnet, schliesst und wann das Fasten beginnt.",
            ))
        }
        item {
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Die Etappen", Icons.Filled.FormatListNumbered)
                    Column(Modifier.padding(vertical = 4.dp)) { FastingStageTrack() }
                    Stage("0–4 h", "Anfangsphase", "Der Körper verarbeitet die letzte Mahlzeit, der Blutzucker ist noch erhöht.")
                    for (m in FastingMilestone.all) Stage("ab ${m.hours} h", m.title, m.text)
                    Stage("Essfenster", "Essen erlaubt", "Zeit für Mahlzeiten. Das Fenster ist so lang wie 24 Stunden minus Fastenziel.")
                }
            }
        }
        item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FastingDemoRing()
                    Text(
                        "Der Ring füllt sich während des Fastens. In der Mitte siehst du, wie lange es noch dauert – ohne Sekunden, auch im Widget und in der Mitteilung auf dem Sperrbildschirm. Dort steht zusätzlich die aktuelle Etappe.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        item {
            Block("Tipps", Icons.Filled.Lightbulb, Brand.carbs, listOf(
                "Trinke Wasser, ungesüssten Tee oder schwarzen Kaffee.",
                "Beginne mit 12 oder 14 Stunden und steigere dich langsam.",
                "Brich das Fasten ab, wenn es dir schlecht geht. Vorzeitig beenden zählt nicht als Fehler.",
                "Unter «Verlauf und Auswertung» siehst du Serie, Dauer und den Vergleich mit deiner Kalorienaufnahme.",
            ))
        }
        item {
            Text(
                "Die Etappen sind grobe Orientierung und individuell verschieden. Keine medizinische Beratung. Bei Schwangerschaft, Diabetes, Essstörungen oder Medikamenten bitte vorher mit einer Ärztin oder einem Arzt sprechen.",
                style = MaterialTheme.typography.bodySmall, color = Tok.secondary,
            )
        }
    }
}

@Composable
private fun Block(title: String, icon: ImageVector, color: Color, lines: List<String>) {
    Card {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = color)
            }
            for (l in lines) Text("• $l", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Stage(time: String, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(time, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Brand.areaStats, modifier = Modifier.width(64.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
        }
    }
}
