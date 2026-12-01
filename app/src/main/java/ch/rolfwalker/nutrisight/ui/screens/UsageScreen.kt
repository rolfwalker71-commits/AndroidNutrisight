package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ai.AIPricing
import ch.rolfwalker.nutrisight.ai.UsageService
import ch.rolfwalker.nutrisight.capture.MemoryService
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.EmptyStateView
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.ValueRow
import ch.rolfwalker.nutrisight.ui.section

/** AI costs of the current month and access to the learned knowledge (UsageSection.swift). */
@Composable
fun UsageScreen() = ListScreen("KI-Kosten & Gedächtnis") { usageSection() }

/** The UsageSection as list content, so the Settings screen can also embed it directly. */
fun androidx.compose.foundation.lazy.LazyListScope.usageSection() = section(
    "KI-Kosten & Gedächtnis",
    "Kosten sind Schätzungen aus den Token-Zahlen und den bekannten Preisen (Stand Oktober 2026), keine Abrechnung. " +
        "Das Gedächtnis merkt sich typische Portionen und von dir bestätigte Nährwerte und nutzt sie bei neuen Analysen.",
) {
    val nav = LocalNav.current
    val summary = UsageService.summary(UsageService.startOfMonthMs())
    ValueRow("Analysen diesen Monat", "${summary.count}")
    RowDivider()
    ValueRow("Geschätzte Kosten", AIPricing.format(summary.costUSD))
    RowDivider()
    ValueRow("Token", "${summary.tokens}")
    for (entry in summary.byModel) {
        RowDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(entry.model, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${entry.count}× · ${AIPricing.format(entry.costUSD)}", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
        }
    }
    RowDivider()
    ListRow(
        "Gelernte Lebensmittel",
        trailing = { Text("${Store.data.memory.size}", color = Tok.secondary) },
        chevron = true,
        onClick = { nav.push { MemoryListScreen() } },
    )
}

/** Learned foods with typical amount; swipe to delete (MemoryListView). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryListScreen() {
    val memories = Store.data.memory.sortedByDescending { it.useCount }
    ListScreen("Gelernte Lebensmittel") {
        if (memories.isEmpty()) item {
            EmptyStateView(
                IllustrationKind.search, "Noch nichts gelernt",
                "Nach einigen gespeicherten Mahlzeiten merkt sich die App typische Portionen und bestätigte Nährwerte.",
                Modifier.fillMaxWidth().padding(32.dp),
            )
        } else section(footer = "Wische nach links, um einen Eintrag zu löschen.") {
            memories.forEachIndexed { i, memory ->
                key(memory.id) {
                    if (i > 0) RowDivider()
                    val state = rememberSwipeToDismissBoxState()
                    SwipeToDismissBox(
                        state = state,
                        enableDismissFromStartToEnd = false,
                        onDismiss = { MemoryService.delete(memory) },
                        backgroundContent = {
                            Box(Modifier.fillMaxSize().background(Tok.red).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                                Icon(Icons.Filled.Delete, "Löschen", tint = Color.White)
                            }
                        },
                    ) {
                        Column(Modifier.fillMaxWidth().background(Tok.card).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(memory.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                if (memory.hasVerifiedNutrients) {
                                    Icon(Icons.Filled.Verified, null, Modifier.size(14.dp), tint = Brand.accent)
                                    Text(" bestätigt", style = MaterialTheme.typography.labelSmall, color = Brand.accent)
                                }
                            }
                            Text(
                                "typisch ${memory.typicalGrams.fmt(0)} g · ${memory.useCount}× verwendet" +
                                    if (memory.hasVerifiedNutrients) " · ${memory.per100g.calories.fmt(0)} kcal/100 g" else "",
                                style = MaterialTheme.typography.bodySmall, color = Tok.secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
