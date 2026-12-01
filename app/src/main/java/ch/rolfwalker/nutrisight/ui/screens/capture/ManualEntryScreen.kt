package ch.rolfwalker.nutrisight.ui.screens.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.capture.DraftItem
import ch.rolfwalker.nutrisight.capture.MealDraft
import ch.rolfwalker.nutrisight.core.MealSource
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.section
import kotlin.math.max

/** Manual entry of a meal with totals (ManualEntryView). */
@Composable
fun ManualEntryScreen(onResult: (MealDraft) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var grams by rememberSaveable { mutableStateOf<Double?>(100.0) }
    var calories by rememberSaveable { mutableStateOf<Double?>(null) }
    var protein by rememberSaveable { mutableStateOf<Double?>(null) }
    var carbs by rememberSaveable { mutableStateOf<Double?>(null) }
    var fat by rememberSaveable { mutableStateOf<Double?>(null) }
    val macroKcal = (protein ?: 0.0) * 4 + (carbs ?: 0.0) * 4 + (fat ?: 0.0) * 9

    fun submit() {
        val g = max(grams ?: 100.0, 1.0)
        val factor = 100 / g
        var per100 = Nutrients.of(
            calories = (calories ?: 0.0) * factor, protein = (protein ?: 0.0) * factor,
            carbs = (carbs ?: 0.0) * factor, fat = (fat ?: 0.0) * factor,
        )
        if (per100.calories == 0.0) per100 = per100.with(NutrientKind.calories, per100.caloriesFromMacros)
        val item = DraftItem(name = name, grams = g, per100g = per100)
        onResult(MealDraft(name = name, source = MealSource.manual, items = listOf(item)))
    }

    ListScreen("Manuell erfassen") {
        section("Mahlzeit") {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { PlainField(name, { name = it }, "Name") }
            RowDivider()
            NumberRow("Menge", grams, "g") { grams = it }
        }
        section("Nährwerte für die ganze Menge") {
            NumberRow("Kalorien", calories, "kcal") { calories = it }
            RowDivider()
            NumberRow("Protein", protein, "g") { protein = it }
            RowDivider()
            NumberRow("Kohlenhydrate", carbs, "g") { carbs = it }
            RowDivider()
            NumberRow("Fett", fat, "g") { fat = it }
            if ((calories ?: 0.0) == 0.0 && macroKcal > 0) {
                RowDivider()
                Text(
                    "Kalorien ergeben sich aus den Makros: ${macroKcal.toInt()} kcal",
                    style = MaterialTheme.typography.bodySmall, color = Tok.secondary, modifier = Modifier.padding(16.dp),
                )
            }
        }
        section {
            TextButton(
                onClick = { submit() }, modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank() && (grams ?: 0.0) > 0,
            ) { Text("Weiter", fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** "Title ...... [value] unit" row with a decimal field. */
@Composable
fun NumberRow(title: String, value: Double?, unit: String, onValue: (Double?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        NumberField(value, onValue, Modifier.width(110.dp))
        Text(unit, color = Tok.secondary, modifier = Modifier.width(40.dp))
    }
}
