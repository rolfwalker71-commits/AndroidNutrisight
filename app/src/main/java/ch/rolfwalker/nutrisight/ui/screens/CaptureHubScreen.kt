package ch.rolfwalker.nutrisight.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.capture.ImageProcessing
import ch.rolfwalker.nutrisight.capture.MealActions
import ch.rolfwalker.nutrisight.capture.MealDraft
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.MealSource
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.CaptureAction
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.MealThumbnail
import ch.rolfwalker.nutrisight.ui.NavStack
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.SectionHeader
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.screens.capture.AnalyzeScreen
import ch.rolfwalker.nutrisight.ui.screens.capture.BarcodeScreen
import ch.rolfwalker.nutrisight.ui.screens.capture.CameraCaptureDialog
import ch.rolfwalker.nutrisight.ui.screens.capture.CaptureMealRow
import ch.rolfwalker.nutrisight.ui.screens.capture.CardColumn
import ch.rolfwalker.nutrisight.ui.screens.capture.FoodSearchScreen
import ch.rolfwalker.nutrisight.ui.screens.capture.FoodSearchState
import ch.rolfwalker.nutrisight.ui.screens.capture.ManualEntryScreen
import ch.rolfwalker.nutrisight.ui.screens.capture.MealEditorContent
import ch.rolfwalker.nutrisight.ui.screens.capture.TextCaptureScreen
import ch.rolfwalker.nutrisight.ui.screens.capture.TextCaptureState
import ch.rolfwalker.nutrisight.ui.screens.capture.rememberCameraPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.WeakHashMap

/** Capture flows whose initial action already ran (the hub leaves the composition when a step is pushed). */
private val startedFlows = WeakHashMap<NavStack, Boolean>()

/**
 * Capture sheet (CaptureHubView): describe, camera, barcode, library, search, manual, water, favourites and recent
 * meals. [initial] opens a sub-flow directly; [arg] = meal id to log again (opens the editor with a copy).
 */
@Composable
fun CaptureHubScreen(initial: CaptureAction, arg: String?, onClose: () -> Unit) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showCamera by remember { mutableStateOf(false) }

    // ---- Steps (CaptureStep) ----
    fun editor(draft: MealDraft) = nav.push { MealEditorContent(draft, onFinish = onClose) }
    fun analyze(photos: List<ByteArray>) = nav.push {
        AnalyzeScreen(photos) { draft -> nav.pop(); editor(draft) }
    }
    fun text() { val s = TextCaptureState(); nav.push { TextCaptureScreen(s) { editor(it) } } }
    fun search() {
        val s = FoodSearchState()
        nav.push { FoodSearchScreen(s) { items, name -> editor(MealDraft(name = name, source = MealSource.search, items = items)) } }
    }
    fun barcode() = nav.push { BarcodeScreen { items, name -> editor(MealDraft(name = name, source = MealSource.barcode, items = items)) } }
    fun manual() = nav.push { ManualEntryScreen { editor(it) } }

    val library = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val jpegs = withContext(Dispatchers.IO) { uris.take(3).mapNotNull { ImageProcessing.jpeg(ctx, it) } }
            if (jpegs.isNotEmpty()) analyze(jpegs)
        }
    }
    fun openLibrary() = library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    // Camera when available and allowed, otherwise the library (like iOS without camera).
    val openCamera = rememberCameraPermission { granted -> if (granted) showCamera = true else openLibrary() }

    LaunchedEffect(Unit) {
        if (startedFlows[nav] == true) return@LaunchedEffect
        startedFlows[nav] = true
        arg?.let { id -> Store.meal(id)?.let { editor(MealDraft.copying(it)); return@LaunchedEffect } }
        when (initial) {
            CaptureAction.photo -> openCamera()
            CaptureAction.barcode -> barcode()
            CaptureAction.text -> text()
            CaptureAction.search -> search()
            CaptureAction.manual -> manual()
            CaptureAction.menu -> Unit
        }
    }

    val favorites = Store.data.meals.filter { it.isFavorite }.sortedBy { it.name.lowercase() }
    val recent = run {
        val seen = HashSet<String>()
        Store.data.meals.sortedByDescending { it.date }.take(40).filter { seen.add(it.name.lowercase()) }.take(8)
    }

    Screen("Erfassen", leading = { TextButton(onClick = onClose) { Text("Schliessen") } }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // One entry: tap and describe, or directly camera / barcode.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp)).background(Tok.card).clickable { text() }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Filled.ChatBubble, null, tint = Brand.fat)
                    Text("Was hast du gegessen?", color = Tok.secondary, maxLines = 1)
                }
                CircleButton(Icons.Filled.CameraAlt, Brand.accent, "Foto aufnehmen") { openCamera() }
                CircleButton(Icons.Filled.QrCodeScanner, Brand.carbs, "Barcode scannen") { barcode() }
            }

            // Less frequent ways as small buttons.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Mediathek", Icons.Filled.PhotoLibrary, Modifier.weight(1f)) { openLibrary() }
                Chip("Suchen", Icons.Filled.Search, Modifier.weight(1f)) { search() }
                Chip("Manuell", Icons.Filled.EditNote, Modifier.weight(1f)) { manual() }
            }

            CardColumn {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.WaterDrop, null, tint = Brand.water, modifier = Modifier.size(18.dp))
                    Text("Wasser", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Brand.water, modifier = Modifier.weight(1f))
                    for (ml in listOf(150, 250, 500)) {
                        OutlinedButton(
                            onClick = { MealActions.addWater(ml.toDouble()); haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Brand.water.copy(alpha = 0.12f), contentColor = Brand.water),
                            border = null,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
                        ) { Text("+$ml") }
                    }
                }
            }

            if (favorites.isNotEmpty()) MealStrip("Favoriten", Icons.Filled.Star, favorites) { editor(MealDraft.copying(it)) }

            if (recent.isNotEmpty()) {
                CardColumn {
                    SectionHeader("Zuletzt gegessen", Icons.Filled.History)
                    for (meal in recent) {
                        Row(
                            Modifier.fillMaxWidth().clickable { editor(MealDraft.copying(meal)) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CaptureMealRow(meal, Modifier.weight(1f))
                            Icon(Icons.Filled.AddCircleOutline, null, tint = Brand.accent)
                        }
                    }
                }
            }
        }
    }

    if (showCamera) {
        CameraCaptureDialog { jpeg ->
            showCamera = false
            if (jpeg != null) analyze(listOf(jpeg))
        }
    }
}

@Composable
private fun CircleButton(icon: ImageVector, color: Color, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color))).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(24.dp)) }
}

@Composable
private fun Chip(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(CircleShape).background(Tok.card).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = Brand.accent)
        Text(" $title", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun MealStrip(title: String, icon: ImageVector, meals: List<Meal>, onPick: (Meal) -> Unit) {
    CardColumn {
        SectionHeader(title, icon)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (meal in meals) {
                Column(Modifier.width(96.dp).clickable { onPick(meal) }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MealThumbnail(meal, 64.dp)
                    Text(meal.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 2)
                    Text("${meal.totals.calories.fmt(0)} kcal", style = MaterialTheme.typography.labelSmall, color = Tok.secondary)
                }
            }
        }
    }
}
