package ch.rolfwalker.nutrisight.ui.screens.capture

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ai.AIService
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.ai.UsageService
import ch.rolfwalker.nutrisight.capture.DraftItem
import ch.rolfwalker.nutrisight.capture.MemoryService
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.data.FoodHit
import ch.rolfwalker.nutrisight.data.OpenFoodFacts
import ch.rolfwalker.nutrisight.data.SwissFood
import ch.rolfwalker.nutrisight.data.SwissFoodDB
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.EmptyStateView
import ch.rolfwalker.nutrisight.ui.ErrorBanner
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.Section
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.ValueRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Search text and results survive pushing the editor. */
class FoodSearchState {
    var query by mutableStateOf("")
    var hits by mutableStateOf<List<FoodHit>>(emptyList())
    var searchedOnce by mutableStateOf(false)
}

/**
 * Search in the Swiss food composition database (offline) and Open Food Facts plus AI estimate for free dishes
 * (FoodSearchView). Delivers the chosen items and a name for the meal.
 */
@Composable
fun FoodSearchScreen(state: FoodSearchState, leading: (@Composable () -> Unit)? = null, onSelect: (List<DraftItem>, String) -> Unit) {
    var searching by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<FoodHit?>(null) }
    var aiLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val q = state.query.trim()

    LaunchedEffect(state.query) {
        if (q.length < 2) { state.hits = emptyList(); state.searchedOnce = false; searching = false; return@LaunchedEffect }
        delay(450)
        searching = true
        val result = OpenFoodFacts.search(q)
        state.hits = result
        searching = false
        state.searchedOnce = true
    }

    fun estimateWithAI() {
        aiLoading = true; error = null
        scope.launch {
            try {
                val client = AIService.client()
                val result = client.estimate(state.query, AIService.context(null))
                UsageService.record(result.usage, "text")
                onSelect(MemoryService.draftItems(result), result.name)
            } catch (e: Exception) {
                error = e.message
            } finally {
                aiLoading = false
            }
        }
    }

    val swiss = remember(q) { SwissFoodDB.search(q, 8) }

    Screen("Lebensmittel suchen", leading = leading) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
            TextField(
                value = state.query, onValueChange = { state.query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text("z. B. Hüttenkäse, Birchermüesli", color = Tok.tertiary) },
                leadingIcon = { Icon(Icons.Filled.Search, null, tint = Tok.secondary) },
                singleLine = true, colors = fieldColors(), shape = RoundedCornerShape(12.dp),
            )
            LazyColumn(Modifier.fillMaxSize()) {
                error?.let { msg -> item { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { ErrorBanner(msg) } } }

                if (q.length >= 3) item {
                    Section(footer = if (!OpenAIKey.hasKey) "Dafür braucht es einen OpenAI-Key." else null) {
                        val enabled = !aiLoading && OpenAIKey.hasKey
                        ListRow(
                            "«${state.query}» mit KI schätzen",
                            titleColor = if (enabled) Brand.accent else Tok.tertiary,
                            leading = { Icon(Icons.Filled.AutoAwesome, null, tint = if (enabled) Brand.accent else Tok.tertiary) },
                            trailing = { if (aiLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
                            onClick = if (enabled) ({ estimateWithAI() }) else null,
                        )
                    }
                }

                if (q.length < 2) item {
                    EmptyStateView(
                        IllustrationKind.search, "Was möchtest du erfassen?",
                        "Suche in der Schweizer Nährwertdatenbank und nach Markenprodukten – oder lass die KI ein Gericht schätzen.",
                        Modifier.fillMaxWidth().padding(24.dp),
                    )
                }

                if (swiss.isNotEmpty()) item {
                    Section("Schweizer Nährwertdatenbank (BLV)", "Amtliche Werte pro 100 g essbarer Anteil, offline verfügbar.") {
                        swiss.forEachIndexed { i, food ->
                            if (i > 0) RowDivider(72.dp)
                            SwissRow(food) { picked = SwissFoodDB.hit(food) }
                        }
                    }
                }

                item {
                    val showHeader = state.hits.isNotEmpty()
                    val empty = state.hits.isEmpty() && !searching && state.searchedOnce
                    if (searching || showHeader) {
                        Section(if (showHeader) "Produkte (Open Food Facts)" else null, if (showHeader) OpenFoodFacts.attribution else null) {
                            if (searching) Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Suche …", color = Tok.secondary)
                            }
                            state.hits.forEachIndexed { i, hit ->
                                if (i > 0 || searching) RowDivider(72.dp)
                                HitRow(hit) { picked = hit }
                            }
                        }
                    }
                    if (empty) {
                        EmptyStateView(
                            IllustrationKind.search, "Nichts gefunden", "Versuche einen anderen Begriff oder lass die KI schätzen.",
                            Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                }
            }
        }
    }

    picked?.let { hit ->
        GramsSheet(hit, onDismiss = { picked = null }) { item ->
            picked = null
            onSelect(listOf(item), item.name)
        }
    }
}

@Composable
private fun SwissRow(food: SwissFood, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Brand.accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Verified, null, tint = Brand.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(food.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            Text(
                "${food.per100g.calories.fmt(0)} kcal / 100 g · ${food.category.split("/").firstOrNull() ?: ""}",
                style = MaterialTheme.typography.bodySmall, color = Tok.secondary, maxLines = 1,
            )
        }
    }
}

@Composable
private fun HitRow(hit: FoodHit, onClick: () -> Unit) {
    val bmp by produceState<Bitmap?>(null, hit.imageURL) { value = hit.imageURL?.let { OpenFoodFacts.image(it) } }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Brand.accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            val b = bmp
            if (b != null) Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Filled.Restaurant, null, tint = Brand.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(hit.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            Text(
                listOfNotNull(hit.brand, "${hit.per100g.calories.fmt(0)} kcal / 100 g").joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = Tok.secondary,
            )
        }
    }
}

/** Choose the amount for a found product (GramsSheet). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GramsSheet(hit: FoodHit, onDismiss: () -> Unit, onAdd: (DraftItem) -> Unit) {
    var grams by remember(hit.id) { mutableStateOf<Double?>(hit.servingGrams ?: 100.0) }
    val g = grams ?: 0.0
    val n = hit.per100g.scaled(g)
    val quick = buildList {
        hit.servingGrams?.let { add("Portion ${it.fmt(0)} g" to it) }
        add("50 g" to 50.0); add("100 g" to 100.0); add("150 g" to 150.0); add("200 g" to 200.0)
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Tok.background) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
                Text("Menge wählen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TextButton(onClick = { onAdd(DraftItem.of(hit, maxOf(g, 1.0))) }, enabled = g > 0) { Text("Hinzufügen", fontWeight = FontWeight.SemiBold) }
            }
            Section {
                Column(Modifier.padding(16.dp)) {
                    Text(hit.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    hit.brand?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Tok.secondary) }
                }
            }
            Section("Menge") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NumberField(grams, { grams = it }, Modifier.width(120.dp), placeholder = "100",
                        textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
                    Text(" g", color = Tok.secondary, modifier = Modifier.weight(1f))
                    IconButton(onClick = { grams = (g - 10).coerceIn(1.0, 2000.0) }) { Icon(Icons.Filled.Remove, "Weniger") }
                    IconButton(onClick = { grams = (g + 10).coerceIn(1.0, 2000.0) }) { Icon(Icons.Filled.Add, "Mehr") }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, amount) in quick) OutlinedButton(onClick = { grams = amount }) { Text(label) }
                }
            }
            Section("Nährwerte") {
                ValueRow("Kalorien", "${n.calories.fmt(0)} kcal"); RowDivider()
                ValueRow("Protein", "${n.protein.fmt(1)} g"); RowDivider()
                ValueRow("Kohlenhydrate", "${n.carbs.fmt(1)} g"); RowDivider()
                ValueRow("Fett", "${n.fat.fmt(1)} g")
            }
            if (hit.source == FoodHit.Source.swiss) {
                Text(SwissFoodDB.attribution, style = MaterialTheme.typography.bodySmall, color = Tok.secondary, modifier = Modifier.padding(horizontal = 32.dp))
            } else {
                Text(OpenFoodFacts.attribution, style = MaterialTheme.typography.bodySmall, color = Tok.secondary, modifier = Modifier.padding(horizontal = 32.dp))
            }
        }
    }
}
