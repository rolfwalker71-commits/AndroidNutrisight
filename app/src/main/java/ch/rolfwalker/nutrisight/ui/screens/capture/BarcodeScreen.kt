package ch.rolfwalker.nutrisight.ui.screens.capture

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.capture.DraftItem
import ch.rolfwalker.nutrisight.data.FoodHit
import ch.rolfwalker.nutrisight.data.OpenFoodFacts
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Illustration
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.section
import kotlinx.coroutines.launch

/** Scan a barcode and look it up in Open Food Facts (BarcodeCaptureView). */
@Composable
fun BarcodeScreen(onSelect: (List<DraftItem>, String) -> Unit) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var scanned by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf<String?>(null) }
    var hit by remember { mutableStateOf<FoodHit?>(null) }
    var manualCode by remember { mutableStateOf("") }
    // null = not asked yet
    var scannerAvailable by remember { mutableStateOf<Boolean?>(if (hasCamera(ctx) && hasCameraPermission(ctx)) true else null) }
    val request = rememberCameraPermission { granted -> scannerAvailable = granted }
    LaunchedEffect(Unit) { if (scannerAvailable == null) request() }

    fun lookup(code: String) {
        if (loading || (code == scanned && notFound == null)) return
        scanned = code; loading = true; notFound = null
        scope.launch {
            try {
                val found = OpenFoodFacts.product(code)
                if (found != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    hit = found
                } else {
                    notFound = "Kein Produkt zu $code gefunden"
                }
            } finally {
                loading = false
            }
        }
    }

    when (scannerAvailable) {
        true -> Screen("Barcode scannen") { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                BarcodeScannerView(Modifier.fillMaxSize()) { lookup(it) }
                val pillMod = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp)
                when {
                    loading -> Pill("Suche ${scanned ?: ""} …", Icons.Filled.Search, pillMod)
                    notFound != null -> Pill(notFound!!, Icons.Filled.Warning, pillMod)
                    else -> Pill("Halte den Barcode ins Bild", Icons.Filled.QrCodeScanner, pillMod)
                }
            }
        }
        false -> ListScreen("Barcode scannen") {
            item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { Illustration(IllustrationKind.barcode, 130.dp) } }
            section {
                Text(
                    "Der Scanner ist auf diesem Gerät nicht verfügbar (z. B. Simulator oder fehlende Kamerarechte). Gib den Barcode von Hand ein.",
                    style = MaterialTheme.typography.bodyMedium, color = Tok.secondary, modifier = Modifier.padding(16.dp),
                )
            }
            section("Barcode") {
                TextField(
                    manualCode, { manualCode = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(),
                    placeholder = { Text("z. B. 7610200000000", color = Tok.tertiary) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors(),
                )
                TextButton(onClick = { lookup(manualCode) }, enabled = manualCode.length >= 8 && !loading, modifier = Modifier.padding(horizontal = 4.dp)) { Text("Suchen") }
            }
            if (loading) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            notFound?.let { msg -> section { Text(msg, color = Brand.over, modifier = Modifier.padding(16.dp)) } }
        }
        null -> Screen("Barcode scannen") { }
    }

    hit?.let { h ->
        GramsSheet(h, onDismiss = { hit = null }) { item ->
            hit = null
            onSelect(listOf(item), item.name)
        }
    }
}
