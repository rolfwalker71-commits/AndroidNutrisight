package ch.rolfwalker.nutrisight.ui.screens.capture

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.capture.DraftItem
import ch.rolfwalker.nutrisight.capture.ItemOrigin
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.data.SwissFoodDB
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.ValueRow
import ch.rolfwalker.nutrisight.ui.section
import kotlin.math.max

/** Edit name, amount and nutrients per 100 g of one ingredient (ItemEditSheet). */
@Composable
fun ItemEditScreen(initial: DraftItem, onCancel: () -> Unit, onSave: (DraftItem) -> Unit) {
    var item by remember { mutableStateOf(initial) }
    val suggestions = remember(item.name) { SwissFoodDB.suggestions(item.name, 5) }

    ListScreen(
        "Zutat bearbeiten",
        leading = { TextButton(onClick = onCancel) { Text("Abbrechen") } },
        actions = {
            TextButton(onClick = { onSave(item) }, enabled = item.name.isNotBlank()) { Text("Fertig", fontWeight = FontWeight.SemiBold) }
        },
    ) {
        section("Zutat") {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { PlainField(item.name, { item = item.copy(name = it) }, "Name") }
            RowDivider()
            NumberRow("Menge", item.grams, "g") { v -> if (v != null) item = item.copy(grams = v) }
        }
        if (suggestions.isNotEmpty()) section(
            "Amtliche Werte (BLV)",
            "Tippe einen Eintrag, um die Nährwerte unten durch die Werte der Schweizer Nährwertdatenbank zu ersetzen.",
        ) {
            suggestions.forEachIndexed { i, food ->
                if (i > 0) RowDivider()
                Row(
                    Modifier.fillMaxWidth().clickable { item = item.copy(per100g = food.per100g, aiPer100g = food.per100g, origin = ItemOrigin.blv) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(food.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                        val n = food.per100g
                        Text(
                            "${n.calories.fmt(0)} kcal · E ${n.protein.fmt(0)} K ${n.carbs.fmt(0)} F ${n.fat.fmt(0)} pro 100 g",
                            style = MaterialTheme.typography.bodySmall, color = Tok.secondary,
                        )
                    }
                    Icon(Icons.Filled.Download, null, tint = Brand.accent)
                }
            }
        }
        section("Nährwerte pro 100 g") {
            NutrientKind.entries.forEachIndexed { i, kind ->
                if (i > 0) RowDivider()
                NumberRow(kind.label, item.per100g[kind], kind.unit) { v -> item = item.copy(per100g = item.per100g.with(kind, max(v ?: 0.0, 0.0))) }
            }
        }
        section("In dieser Portion") {
            val n = item.nutrients
            ValueRow("Kalorien", "${n.calories.fmt(0)} kcal")
            RowDivider()
            ValueRow("Protein / Kohlenh. / Fett", "${n.protein.fmt(0)} / ${n.carbs.fmt(0)} / ${n.fat.fmt(0)} g")
        }
    }
}
