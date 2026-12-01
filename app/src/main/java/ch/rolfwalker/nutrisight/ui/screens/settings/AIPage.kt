package ch.rolfwalker.nutrisight.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ai.AIModelOption
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.ListRow
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.RowDivider
import ch.rolfwalker.nutrisight.ui.Tok
import ch.rolfwalker.nutrisight.ui.screens.UsageScreen
import kotlinx.coroutines.launch

private sealed interface KeyStatus {
    data object Idle : KeyStatus
    data object Checking : KeyStatus
    data object Ok : KeyStatus
    data class Failed(val message: String) : KeyStatus
}

/** A single-line text field inside a list row (SecureField / TextField in a Form). */
@Composable
fun RowTextField(value: String, placeholder: String, onValue: (String) -> Unit, secure: Boolean = false) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(placeholder, color = Tok.tertiary, style = MaterialTheme.typography.bodyLarge)
        BasicTextField(
            value = value, onValueChange = onValue, singleLine = true,
            textStyle = TextStyle(color = Tok.label, fontSize = MaterialTheme.typography.bodyLarge.fontSize),
            cursorBrush = SolidColor(Brand.accent),
            visualTransformation = if (secure) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (secure) KeyboardType.Password else KeyboardType.Ascii,
                capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** «KI und Kosten» (aiSection + UsageSection, which is its own screen on Android). */
@Composable
fun AIPage() {
    SettingsObserver()
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val d = Settings.data
    var keyInput by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<KeyStatus>(KeyStatus.Idle) }
    val hasKey = OpenAIKey.hasKey

    fun saveKey() {
        val key = keyInput.trim()
        status = KeyStatus.Checking
        scope.launch {
            status = try {
                KeyCheck.verify(key)
                OpenAIKey.save(key)
                keyInput = ""
                KeyStatus.Ok
            } catch (e: Exception) {
                KeyStatus.Failed(e.message ?: "Prüfung fehlgeschlagen")
            }
        }
    }

    val hint = AIModelOption.all.firstOrNull { it.id == d.model }?.hint ?: ""
    ListScreen("KI und Kosten") {
        item {
            IconSection(
                "KI (OpenAI)", Icons.Filled.AutoAwesome, Brand.areaStats,
                footer = "Dein Key bleibt auf diesem Gerät und wird nur direkt an OpenAI gesendet. Fotos werden zur Analyse an OpenAI übertragen. $hint",
            ) {
                if (hasKey) {
                    TextRow("OpenAI-Key sicher auf diesem Gerät gespeichert", color = Brand.accent, icon = Icons.Filled.VerifiedUser)
                    RowDivider()
                }
                RowTextField(keyInput, if (hasKey) "Neuen Key eingeben, um zu ersetzen" else "sk-…", { keyInput = it; if (status !is KeyStatus.Checking) status = KeyStatus.Idle }, secure = true)
                RowDivider()
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { saveKey() }, enabled = keyInput.trim().length >= 20 && status !is KeyStatus.Checking) { Text("Speichern & prüfen") }
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    when (val s = status) {
                        KeyStatus.Checking -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        KeyStatus.Ok -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.CheckCircle, null, tint = Brand.accent, modifier = Modifier.size(18.dp))
                            Text("Gültig", color = Brand.accent, style = MaterialTheme.typography.bodyMedium)
                        }
                        is KeyStatus.Failed -> Text(s.message, color = Brand.over, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(2f))
                        KeyStatus.Idle -> {}
                    }
                }
                if (hasKey) {
                    RowDivider()
                    ListRow("Key entfernen", titleColor = Tok.red, onClick = { OpenAIKey.save(""); status = KeyStatus.Idle })
                }
                RowDivider()
                val options = AIModelOption.all.map { it.id to it.label } +
                    (if (AIModelOption.all.none { it.id == d.model }) listOf(d.model to d.model) else emptyList())
                PickerRow("Modell", options, d.model) { v -> Settings.update { it.copy(model = v) } }
                RowDivider()
                var modelText by remember { mutableStateOf(d.model) }
                androidx.compose.runtime.LaunchedEffect(d.model) { if (modelText.trim() != d.model) modelText = d.model }
                RowTextField(modelText, "Eigene Modell-ID", { v ->
                    modelText = v
                    if (v.isNotBlank()) Settings.update { it.copy(model = v.trim()) }
                })
            }
        }
        item {
            IconSection {
                ListRow("Nutzung und Kosten", leading = { IconBadge(Icons.Filled.BarChart, Brand.areaStats, 30.dp) }, chevron = true, onClick = { nav.push { UsageScreen() } })
            }
        }
    }
}
