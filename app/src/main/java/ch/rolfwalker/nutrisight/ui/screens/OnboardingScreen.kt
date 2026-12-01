package ch.rolfwalker.nutrisight.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.core.ActivityLevel
import ch.rolfwalker.nutrisight.core.GoalMode
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Sex
import ch.rolfwalker.nutrisight.health.HealthConnect
import ch.rolfwalker.nutrisight.health.HealthSync
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Card
import ch.rolfwalker.nutrisight.ui.Illustration
import ch.rolfwalker.nutrisight.ui.IllustrationKind
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.screens.settings.KeyCheck
import ch.rolfwalker.nutrisight.ui.screens.settings.NumberRow
import ch.rolfwalker.nutrisight.ui.screens.settings.PickerRow
import ch.rolfwalker.nutrisight.ui.screens.settings.RowTextField
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * First start (OnboardingView.swift): profile, OpenAI key, Health Connect. The iOS step «Bilder für deine Gerichte»
 * (Apple Intelligence Image Playground) does not exist on Android.
 */
@Composable
fun OnboardingScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(0) }
    val lastStep = 2

    var sex by rememberSaveable { mutableStateOf<Sex?>(null) }
    var birthYear by rememberSaveable { mutableStateOf<Double?>(null) }
    var height by rememberSaveable { mutableStateOf<Double?>(null) }
    var weight by rememberSaveable { mutableStateOf<Double?>(null) }
    var activity by rememberSaveable { mutableStateOf(ActivityLevel.moderate) }
    var goal by rememberSaveable { mutableStateOf(GoalMode.maintain) }
    var keyInput by remember { mutableStateOf("") }
    var keyState by remember { mutableStateOf<String?>(null) }
    var checkingKey by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var healthConnected by remember { mutableStateOf(false) }
    val healthAvailable = remember { HealthConnect.isAvailable(ctx) }

    BackHandler(enabled = step > 0) { step-- }

    fun verify() {
        checkingKey = true; keyState = null
        scope.launch {
            try {
                val key = keyInput.trim()
                KeyCheck.verify(key)
                OpenAIKey.save(key); keyInput = ""; keyState = "✓ Key gespeichert"
            } catch (e: Exception) {
                keyState = e.message
            }
            checkingKey = false
        }
    }

    fun finish() {
        Settings.update { d ->
            d.copy(
                sex = sex ?: d.sex,
                birthYear = birthYear?.roundToInt() ?: d.birthYear,
                heightCm = height ?: d.heightCm,
                activity = activity,
                goalMode = goal,
            )
        }
        scope.launch {
            weight?.let { HealthSync.addWeight(ctx, it) }
            Settings.recalculateGoalsIfNeeded()
            Settings.update { it.copy(onboardingDone = true) }
        }
    }

    Column(Modifier.fillMaxSize().background(Tok.background).systemBarsPadding().imePadding()) {
        LinearProgressIndicator(
            progress = { (step + 1f) / (lastStep + 1f) }, color = Brand.accent,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp),
        )
        AnimatedContent(step, modifier = Modifier.weight(1f), label = "step") { s ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when (s) {
                    0 -> {
                        Header("Willkommen bei NutriSight", "Foto machen, Zutaten und Nährwerte erkennen lassen – fertig. Erzähl kurz etwas über dich, damit dein Tagesziel passt.", IllustrationKind.plate)
                        Card(padding = 0.dp) {
                            Column {
                                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(12.dp)) {
                                    val options = listOf<Pair<Sex?, String>>(null to "–") + Sex.entries.map { it to it.label }
                                    options.forEachIndexed { i, (value, label) ->
                                        SegmentedButton(
                                            selected = sex == value, onClick = { sex = value },
                                            shape = SegmentedButtonDefaults.itemShape(i, options.size),
                                            colors = SegmentedButtonDefaults.colors(activeContainerColor = Brand.accent.copy(alpha = 0.18f)),
                                        ) { Text(label, maxLines = 1) }
                                    }
                                }
                                RowDivider()
                                NumberRow("Geburtsjahr", birthYear, "1990", decimal = false) { birthYear = it }
                                RowDivider()
                                NumberRow("Grösse", height, "175", "cm", unitWidth = 28.dp) { height = it }
                                RowDivider()
                                NumberRow("Gewicht", weight, "70", "kg", unitWidth = 28.dp) { weight = it }
                                RowDivider()
                                PickerRow("Aktivität", ActivityLevel.entries.map { it to it.label }, activity) { activity = it }
                                RowDivider()
                                PickerRow("Ziel", GoalMode.entries.map { it to it.label }, goal) { goal = it }
                            }
                        }
                    }
                    1 -> {
                        Header("Dein OpenAI-Key", "Für die Foto-Analyse nutzt NutriSight dein eigenes OpenAI-Konto. Der Key liegt verschlüsselt auf deinem Gerät. Du kannst diesen Schritt überspringen und ihn später in den Einstellungen eintragen.", IllustrationKind.key)
                        Card {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Tok.fill)) {
                                    RowTextField(keyInput, "sk-…", { keyInput = it }, secure = true)
                                }
                                keyState?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("✓")) Brand.accent else Brand.over)
                                }
                                OutlinedButton(onClick = { verify() }, enabled = keyInput.length >= 20 && !checkingKey, modifier = Modifier.fillMaxWidth()) {
                                    if (checkingKey) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Key prüfen & speichern")
                                }
                            }
                        }
                    }
                    else -> {
                        Header("Health Connect", "Optional: NutriSight übernimmt Gewicht, Grösse und Aktivität aus Health Connect und schreibt deine Mahlzeiten und dein Wasser dorthin zurück.", IllustrationKind.heart)
                        Card {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                FeatureLabel(Icons.Filled.MonitorWeight, "Gewicht und Körperdaten automatisch übernehmen")
                                FeatureLabel(Icons.AutoMirrored.Filled.DirectionsRun, "Aktivkalorien zum Tagesbudget zählen")
                                FeatureLabel(Icons.Filled.SaveAlt, "Mahlzeiten, Nährstoffe und Wasser in Health Connect speichern")
                                if (!healthAvailable) {
                                    Text("Health Connect ist auf diesem Gerät nicht verfügbar.", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
                                    if (HealthConnect.needsInstall(ctx)) TextButton(onClick = { HealthConnect.openInstall(ctx) }) {
                                        Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Health Connect installieren")
                                    }
                                }
                                Button(
                                    onClick = {
                                        connecting = true
                                        scope.launch {
                                            healthConnected = HealthSync.connect(ctx)
                                            if (healthConnected) {
                                                val d = Settings.data
                                                sex = d.sex ?: sex; birthYear = d.birthYear?.toDouble() ?: birthYear
                                                height = d.heightCm ?: height; weight = d.weightKg ?: weight
                                            }
                                            connecting = false
                                        }
                                    },
                                    enabled = !connecting && !healthConnected && healthAvailable,
                                    colors = ButtonDefaults.buttonColors(containerColor = Tok.pink),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (connecting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                    else {
                                        Icon(if (healthConnected) Icons.Filled.Check else Icons.Filled.Favorite, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (healthConnected) "Verbunden" else "Mit Health Connect verbinden")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // Footer bar
        Row(
            Modifier.fillMaxWidth().background(Tok.card).padding(horizontal = 24.dp, vertical = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) TextButton(onClick = { step-- }) { Text("Zurück") }
            Spacer(Modifier.weight(1f))
            val title = when {
                step == lastStep -> "Los geht's"
                step == 1 && keyInput.isEmpty() && !OpenAIKey.hasKey -> "Überspringen"
                else -> "Weiter"
            }
            Button(onClick = { if (step == lastStep) finish() else step++ }) { Text(title) }
        }
    }
}

@Composable
private fun Header(title: String, text: String, art: IllustrationKind) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Illustration(art, 150.dp) }
        Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(text, color = Tok.secondary, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FeatureLabel(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = Brand.accent, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
