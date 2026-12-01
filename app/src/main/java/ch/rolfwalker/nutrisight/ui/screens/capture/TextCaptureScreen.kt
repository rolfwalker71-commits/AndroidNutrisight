package ch.rolfwalker.nutrisight.ui.screens.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ai.AIService
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.ai.UsageService
import ch.rolfwalker.nutrisight.capture.MealDraft
import ch.rolfwalker.nutrisight.capture.MemoryService
import ch.rolfwalker.nutrisight.core.MealSource
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ErrorBanner
import ch.rolfwalker.nutrisight.ui.Illustration
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.InfoBanner
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.Tok
import kotlinx.coroutines.launch

/** State that survives pushing the editor (the screen leaves the composition). */
class TextCaptureState { var text by mutableStateOf("") }

private val examples = listOf(
    "2 Spiegeleier mit Toast und Avocado", "Grosser Latte Macchiato mit Hafermilch",
    "Schweizer Rösti mit Spiegelei und Speck", "Joghurt natur 200 g mit Honig und Nüssen",
)

/** Describe a meal in words, OpenAI estimates it (TextCaptureView). */
@Composable
fun TextCaptureScreen(state: TextCaptureState, onResult: (MealDraft) -> Unit) {
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val canEstimate = OpenAIKey.hasKey
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun estimate() {
        loading = true; error = null; focusManager.clearFocus()
        scope.launch {
            try {
                val client = AIService.client()
                val result = client.estimate(state.text, AIService.context(null))
                UsageService.record(result.usage, "text")
                val items = MemoryService.draftItems(result)
                onResult(MealDraft.of(result, MealSource.text, null, items))
            } catch (e: Exception) {
                error = e.message
            } finally {
                loading = false
            }
        }
    }

    Screen("Beschreiben") { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            error?.let { ErrorBanner(it) }
            Illustration(IllustrationKind.text, 120.dp)
            CardColumn {
                Text("Was hast du gegessen?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                PlainField(
                    state.text, { state.text = it }, "Beschreibe Gericht und wenn möglich Mengen",
                    Modifier.focusRequester(focus), singleLine = false, minLines = 3, maxLines = 8,
                )
            }
            CardColumn(spacing = 8.dp) {
                Text("Beispiele", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Tok.secondary)
                for (example in examples) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Tok.fill).clickable { state.text = example }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(example, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.NorthWest, null, Modifier.size(16.dp), tint = Tok.secondary)
                    }
                }
            }
            ProminentButton(
                "Nährwerte schätzen", Icons.Filled.AutoAwesome,
                enabled = state.text.trim().length >= 3 && canEstimate, loading = loading,
            ) { estimate() }
            if (!canEstimate) InfoBanner("Dafür braucht es einen OpenAI-Key (Einstellungen).", Icons.Filled.Key, Brand.carbs)
        }
    }
}
