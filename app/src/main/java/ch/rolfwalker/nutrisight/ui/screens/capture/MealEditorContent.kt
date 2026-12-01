package ch.rolfwalker.nutrisight.ui.screens.capture

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.nutrisight.ai.AIPricing
import ch.rolfwalker.nutrisight.ai.AIService
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.ai.UsageService
import ch.rolfwalker.nutrisight.capture.DraftItem
import ch.rolfwalker.nutrisight.capture.ImageProcessing
import ch.rolfwalker.nutrisight.capture.ItemOrigin
import ch.rolfwalker.nutrisight.capture.MealActions
import ch.rolfwalker.nutrisight.capture.MealDraft
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ErrorBanner
import ch.rolfwalker.nutrisight.ui.Illustration
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.InfoBanner
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.icon
import ch.rolfwalker.nutrisight.ui.section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val scales = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0)

/**
 * Check and edit a meal before saving (MealEditorView). [onFinish] closes the flow (capture sheet) or pops back
 * (editing from Today). Sub-sheets are full-screen dialogs so the draft stays in the composition.
 */
@Composable
fun MealEditorContent(draft: MealDraft, onFinish: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var scale by remember { mutableDoubleStateOf(1.0) }
    var editingItem by remember { mutableStateOf<DraftItem?>(null) }
    var addingItem by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    val searchState = remember { FoodSearchState() }

    Screen(if (draft.existing == null) "Mahlzeit prüfen" else "Bearbeiten") { pad ->
        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).imePadding()) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                headerSection(draft)
                summarySection(draft)
                itemsSection(draft, onEdit = { editingItem = it }, onAdd = { addingItem = true })
                if (draft.items.isNotEmpty()) section("Portion anpassen") {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(12.dp)) {
                        scales.forEachIndexed { i, s ->
                            SegmentedButton(
                                selected = scale == s,
                                onClick = { if (s != scale) { draft.scaleAll(s / scale); scale = s } },
                                shape = SegmentedButtonDefaults.itemShape(i, scales.size),
                                icon = {},
                            ) { Text(if (s == 1.0) "1×" else "${s.fmt(2)}×", fontSize = 12.sp, maxLines = 1) }
                        }
                    }
                }
                section {
                    ListRow(
                        "Alle Nährwerte",
                        trailing = { Icon(if (showDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = Tok.secondary) },
                        onClick = { showDetails = !showDetails },
                    )
                    if (showDetails) {
                        val totals = draft.totals
                        for (kind in NutrientKind.entries) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                                Text(kind.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text("${totals[kind].fmt(maxOf(kind.digits, 1))} ${kind.unit}", style = MaterialTheme.typography.bodyMedium, color = Tok.secondary)
                            }
                        }
                    }
                }
                section {
                    ListRow(
                        "Als Favorit merken",
                        leading = { Icon(Icons.Filled.Star, null, tint = Brand.accent) },
                        trailing = { Switch(draft.isFavorite, { draft.isFavorite = it }) },
                        onClick = { draft.isFavorite = !draft.isFavorite },
                    )
                    RowDivider()
                    Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        PlainField(draft.note, { draft.note = it }, "Notiz", singleLine = false, maxLines = 4)
                    }
                    draft.existing?.let { meal ->
                        RowDivider()
                        ListRow(
                            "Mahlzeit löschen", titleColor = Tok.red,
                            leading = { Icon(Icons.Filled.Delete, null, tint = Tok.red) },
                            onClick = { MealActions.delete(meal); onFinish() },
                        )
                    }
                }
            }
            // Save bar
            Box(Modifier.fillMaxWidth().background(Tok.card).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                ProminentButton("Speichern", Icons.Filled.Check, enabled = draft.items.isNotEmpty(), loading = saving) {
                    saving = true
                    draft.save()
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onFinish()
                }
            }
        }
    }

    editingItem?.let { item ->
        FullScreenSheet(onDismiss = { editingItem = null }) {
            ItemEditScreen(item, onCancel = { editingItem = null }) { updated -> draft.update(updated); editingItem = null }
        }
    }
    if (addingItem) {
        FullScreenSheet(onDismiss = { addingItem = false }) {
            FoodSearchScreen(searchState, leading = { TextButton(onClick = { addingItem = false }) { Text("Abbrechen") } }) { items, _ ->
                draft.items.addAll(items)
                addingItem = false
            }
        }
    }
}

// ---- Sections -----------------------------------------------------------------------------------------------------

/** Image prompt (playgroundConcept on iOS) plus a hint for the photo style. */
private fun imagePrompt(draft: MealDraft): String {
    val ingredients = draft.items.take(4).joinToString(", ") { it.name }
    val base = draft.name.trim().ifEmpty { draft.items.firstOrNull()?.name ?: "Mahlzeit" }
    val concept = if (ingredients.isEmpty()) base else "$base mit $ingredients, appetitlich angerichtet auf einem Teller"
    return "$concept. Realistisches Foodfoto, natürliches Licht, ohne Text."
}

@OptIn(ExperimentalMaterial3Api::class)
private fun LazyListScope.headerSection(draft: MealDraft) = item {
    val scope = rememberCoroutineScope()
    var generating by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var typeMenu by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    fun generate() {
        generating = true; imageError = null
        scope.launch {
            try {
                val (bytes, usage) = AIService.client().generateImage(imagePrompt(draft))
                val jpeg = withContext(Dispatchers.Default) { ImageProcessing.jpeg(bytes, 800, 0.8f) }
                UsageService.record(usage, "image")
                if (jpeg != null) draft.setPhoto(jpeg, generated = true)
            } catch (e: Exception) {
                imageError = e.message
            } finally {
                generating = false
            }
        }
    }

    ch.rolfwalker.nutrisight.ui.Section {
        draft.photo?.let { data ->
            val bmp = rememberBitmap(data)
            if (bmp != null) {
                Image(
                    bmp.asImageBitmap(), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.padding(8.dp).fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)),
                )
            }
        }
        if (draft.photo == null && OpenAIKey.hasKey) {
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !generating) { generate() }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Illustration(IllustrationKind.generated, 54.dp)
                Column(Modifier.weight(1f)) {
                    Text("Bild erstellen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Mit OpenAI (gpt-image-1), kostet ein paar Rappen", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
                }
                if (generating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Tok.tertiary)
            }
            RowDivider()
        } else if (draft.imageIsGenerated) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, null, Modifier.size(14.dp), tint = Tok.secondary)
                Text(" Erstellt mit KI", style = MaterialTheme.typography.bodySmall, color = Tok.secondary, modifier = Modifier.weight(1f))
                if (generating) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else TextButton(onClick = { generate() }) { Text("Neu") }
                TextButton(onClick = { draft.setPhoto(null, generated = false) }, enabled = !generating) { Text("Entfernen", color = Tok.red) }
            }
            RowDivider()
        }
        imageError?.let { Box(Modifier.padding(8.dp)) { ErrorBanner(it) } }

        Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            PlainField(
                draft.name, { draft.name = it }, "Name der Mahlzeit",
                textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        RowDivider()
        Box {
            ListRow(
                "Art",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(draft.mealType.icon(), null, Modifier.size(18.dp), tint = Brand.color(draft.mealType))
                        Text(draft.mealType.label, color = Tok.secondary)
                    }
                },
                onClick = { typeMenu = true },
            )
            DropdownMenu(typeMenu, { typeMenu = false }, Modifier.align(Alignment.TopEnd)) {
                for (t in MealType.entries) DropdownMenuItem(
                    { Text(t.label) }, { draft.mealType = t; typeMenu = false },
                    leadingIcon = { Icon(t.icon(), null, tint = Brand.color(t)) },
                )
            }
        }
        RowDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Zeitpunkt", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Chip(Fmt.date(draft.date)) { pickDate = true }
            Box(Modifier.width(6.dp))
            Chip(Fmt.time(draft.date)) { pickTime = true }
        }
    }

    if (pickDate) {
        val day = Days.of(draft.date)
        val state = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        val t = Fmt.zdt(draft.date)
                        draft.date = Days.at(d, t.hour, t.minute)
                    }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Abbrechen") } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val t = Fmt.zdt(draft.date)
        val state = rememberTimePickerState(t.hour, t.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = { draft.date = Days.at(Days.of(draft.date), state.hour, state.minute); pickTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Abbrechen") } },
            text = { TimePicker(state) },
        )
    }
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Tok.fill).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

private fun LazyListScope.summarySection(draft: MealDraft) = item {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val c = draft.confidence
        if (draft.needsPortionInput) {
            InfoBanner("Die KI ist bei den Mengen unsicher. Prüfe die Gramm-Angaben unten.", Icons.Filled.Scale, Brand.carbs)
        } else if (c != null && c < 0.7) {
            InfoBanner("Mittlere Sicherheit (${(c * 100).toInt()} %). Mengen kurz prüfen.", Icons.Filled.Help, Brand.carbs)
        }
        if (draft.corrections.isNotEmpty()) {
            InfoBanner("Automatisch angepasst:\n" + draft.corrections.joinToString("\n") { "• $it" }, Icons.Filled.AutoFixHigh, Brand.carbs)
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Tok.card).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val totals = draft.totals
            Row(verticalAlignment = Alignment.Bottom) {
                Text(totals.calories.fmt(0), fontSize = 44.sp, fontWeight = FontWeight.Bold)
                Text(" kcal", style = MaterialTheme.typography.titleMedium, color = Tok.secondary, modifier = Modifier.padding(bottom = 8.dp).weight(1f))
                Text("${draft.totalGrams.fmt(0)} g", style = MaterialTheme.typography.titleMedium, color = Tok.secondary, modifier = Modifier.padding(bottom = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((kind, value) in listOf(NutrientKind.protein to totals.protein, NutrientKind.carbs to totals.carbs, NutrientKind.fat to totals.fat)) {
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Brand.color(kind).copy(alpha = 0.14f)).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("${value.fmt(0)} g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(kind.label, style = MaterialTheme.typography.labelSmall, color = Tok.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (draft.aiNotes.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.AutoAwesome, null, Modifier.size(16.dp), tint = Tok.secondary)
                    Text(draft.aiNotes, style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
                }
            }
            draft.usage?.let { u ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Speed, null, Modifier.size(14.dp), tint = Tok.tertiary)
                    Text("${u.model} · ${u.totalTokens} Token · ${AIPricing.format(u.costUSD)}", style = MaterialTheme.typography.labelSmall, color = Tok.tertiary)
                }
            }
        }
    }
}

private data class OriginTag(val text: String, val icon: ImageVector, val color: Color)

private fun originTag(origin: ItemOrigin): OriginTag? = when (origin) {
    ItemOrigin.memory -> OriginTag("aus deinem Verlauf", Icons.Filled.History, Brand.accentDeep)
    ItemOrigin.database -> OriginTag("Produktdatenbank", Icons.Filled.QrCodeScanner, Brand.carbs)
    ItemOrigin.blv -> OriginTag("Schweizer Nährwertdatenbank", Icons.Filled.Verified, Brand.accent)
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
private fun LazyListScope.itemsSection(draft: MealDraft, onEdit: (DraftItem) -> Unit, onAdd: () -> Unit) = section(
    "Zutaten", "Tippe eine Zutat an, um Name und Nährwerte pro 100 g zu ändern. Wische zum Entfernen.",
) {
    draft.items.forEachIndexed { index, item ->
        key(item.id) {
            if (index > 0) RowDivider()
            val state = rememberSwipeToDismissBoxState()
            SwipeToDismissBox(
                state = state,
                enableDismissFromStartToEnd = false,
                onDismiss = { draft.remove(item.id) },
                backgroundContent = {
                    Box(Modifier.fillMaxSize().background(Tok.red).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                        Icon(Icons.Filled.Delete, "Entfernen", tint = Color.White)
                    }
                },
            ) {
                ItemRow(draft, item) { onEdit(item) }
            }
        }
    }
    if (draft.items.isNotEmpty()) RowDivider()
    ListRow("Zutat hinzufügen", titleColor = Brand.accent, leading = { Icon(Icons.Filled.AddCircle, null, tint = Brand.accent) }, onClick = onAdd)
}

@Composable
private fun ItemRow(draft: MealDraft, item: DraftItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Tok.card).clickable(onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val n = item.nutrients
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                "${n.calories.fmt(0)} kcal · E ${n.protein.fmt(0)} K ${n.carbs.fmt(0)} F ${n.fat.fmt(0)}",
                style = MaterialTheme.typography.bodySmall, color = Tok.secondary,
            )
            originTag(item.origin)?.let { tag ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(tag.icon, null, Modifier.size(12.dp), tint = tag.color)
                    Text(tag.text, style = MaterialTheme.typography.labelSmall, color = tag.color)
                }
            }
        }
        NumberField(item.grams, { v -> if (v != null) draft.setGrams(item.id, v) }, Modifier.width(84.dp))
        Text("g", color = Tok.secondary)
    }
}
