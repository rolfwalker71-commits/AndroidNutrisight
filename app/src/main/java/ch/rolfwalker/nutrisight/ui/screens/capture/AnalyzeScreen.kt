package ch.rolfwalker.nutrisight.ui.screens.capture

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ai.AIService
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.ai.UsageService
import ch.rolfwalker.nutrisight.capture.ImageProcessing
import ch.rolfwalker.nutrisight.capture.MealDraft
import ch.rolfwalker.nutrisight.capture.MemoryService
import ch.rolfwalker.nutrisight.core.MealSource
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ErrorBanner
import ch.rolfwalker.nutrisight.ui.InfoBanner
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.Tok
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val phrases = listOf("Erkenne Zutaten …", "Schätze Portionen …", "Berechne Nährwerte …")
private const val MAX_PHOTOS = 3

/** Check the photo(s), optional hint, analyse with OpenAI (AnalyzeView). */
@Composable
fun AnalyzeScreen(initialPhotos: List<ByteArray>, onResult: (MealDraft) -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val photos = remember { mutableStateListOf<ByteArray>().apply { addAll(initialPhotos.take(MAX_PHOTOS)) } }
    var hint by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    var phraseIndex by remember { mutableIntStateOf(0) }
    var showCamera by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val library = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val jpeg = withContext(Dispatchers.IO) { ImageProcessing.jpeg(ctx, uri) }
            if (jpeg != null && photos.size < MAX_PHOTOS) photos.add(jpeg)
        }
    }
    val openCamera = rememberCameraPermission { granted -> if (granted) showCamera = true else library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(loading) {
        while (loading) { delay(1600); phraseIndex = (phraseIndex + 1) % phrases.size }
    }

    fun analyze() {
        loading = true; failed = null
        scope.launch {
            try {
                val client = AIService.client()
                val result = client.analyzePhotos(photos.toList(), AIService.context(hint))
                UsageService.record(result.usage, "photo")
                val items = MemoryService.draftItems(result)
                val draft = MealDraft.of(result, MealSource.photo, photos.firstOrNull(), items)
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                loading = false
                onResult(draft)
            } catch (e: Exception) {
                loading = false
                failed = e.message
            }
        }
    }

    Screen("Foto prüfen") { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            photos.firstOrNull()?.let { first ->
                PhotoBox(first, 300.dp) {
                    if (loading) Box(Modifier.fillMaxSize()) {
                        ScanOverlay()
                        Pill(phrases[phraseIndex], modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
                    }
                }
            }

            // Further photos of the same dish improve the amount estimate.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                photos.forEachIndexed { index, data ->
                    val thumb = remember(data) { ImageProcessing.thumbnail(data, 160) }
                    Box(Modifier.size(56.dp)) {
                        if (thumb != null) Image(thumb.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
                        if (photos.size > 1 && !loading) {
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(22.dp).clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.6f)).clickable { photos.removeAt(index) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.Close, "Entfernen", tint = Color.White, modifier = Modifier.size(14.dp)) }
                        }
                    }
                }
                if (photos.size < MAX_PHOTOS && !loading) {
                    Box {
                        Column(
                            Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Tok.fill).clickable { menu = true },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Filled.Add, null, Modifier.size(20.dp))
                            Text("Foto", style = MaterialTheme.typography.labelSmall)
                        }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Kamera") }, { menu = false; openCamera() }, leadingIcon = { Icon(Icons.Filled.CameraAlt, null) })
                            DropdownMenuItem({ Text("Mediathek") }, {
                                menu = false
                                library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }, leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null) })
                        }
                    }
                }
                Text(
                    if (photos.size > 1) "${photos.size} Fotos" else "Tipp: ein zweites Foto von der Seite hilft bei der Menge",
                    style = MaterialTheme.typography.bodySmall, color = Tok.secondary, textAlign = TextAlign.End, modifier = Modifier.weight(1f),
                )
            }

            failed?.let { ErrorBanner(it) }

            if (!OpenAIKey.hasKey) {
                InfoBanner(
                    "Es ist noch kein OpenAI-Key hinterlegt. Trage ihn unter Einstellungen ein oder erfasse die Mahlzeit manuell.",
                    Icons.Filled.Key, Brand.carbs,
                )
            }

            CardColumn(spacing = 8.dp) {
                Text("Hinweis für die KI (optional)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                PlainField(hint, { hint = it }, "z. B. «halbe Portion», «mit Haferdrink»", singleLine = false, maxLines = 3)
            }

            ProminentButton(
                if (loading) "Analysiere …" else "Mit KI analysieren", Icons.Filled.AutoAwesome,
                enabled = !loading && OpenAIKey.hasKey && photos.isNotEmpty(),
            ) { analyze() }

            TextButton(
                onClick = { onResult(MealDraft(source = MealSource.manual, photo = photos.firstOrNull())) },
                enabled = !loading, modifier = Modifier.fillMaxWidth(),
            ) { Text("Ohne KI manuell erfassen") }
        }
    }

    if (showCamera) {
        CameraCaptureDialog { jpeg ->
            showCamera = false
            if (jpeg != null && photos.size < MAX_PHOTOS) photos.add(jpeg)
        }
    }
}
