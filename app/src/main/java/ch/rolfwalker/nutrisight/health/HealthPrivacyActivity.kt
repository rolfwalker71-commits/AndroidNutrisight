package ch.rolfwalker.nutrisight.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.ui.NutriTheme
import ch.rolfwalker.nutrisight.ui.Screen
import ch.rolfwalker.nutrisight.ui.Section
import ch.rolfwalker.nutrisight.ui.Tok

/**
 * Privacy notice Health Connect shows from its permission screen
 * (ACTION_SHOW_PERMISSIONS_RATIONALE, and VIEW_PERMISSION_USAGE via the activity alias on Android 14+).
 */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NutriTheme {
                Screen("Datenschutz", leading = { IconButton(onClick = { finish() }) { Icon(Icons.Filled.Close, "Schliessen") } }) { pad ->
                    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Section("NutriSight und Health Connect") {
                            Text(
                                "NutriSight liest Gewicht, Grösse, Aktivkalorien, Schritte, Grundumsatz, Ruhepuls, Körperfett, Trainings und Schlaf, " +
                                    "um dein Tagesziel, dein Gewicht und deine Statistik aktuell zu halten. Aktivkalorien werden auf Wunsch zum Teil " +
                                    "zum Tagesbudget addiert.\n\nNutriSight schreibt deine erfassten Mahlzeiten mit ihren Nährwerten, dein Wasser und " +
                                    "deine Gewichte nach Health Connect, damit andere Apps sie nutzen können.\n\nDie Daten bleiben auf diesem Gerät. " +
                                    "Sie werden nicht an Dritte weitergegeben; nur Fotos und Beschreibungen, die du analysieren lässt, gehen direkt " +
                                    "an OpenAI. Die Berechtigungen kannst du jederzeit in Health Connect ändern.",
                                style = MaterialTheme.typography.bodyMedium, color = Tok.label, modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
