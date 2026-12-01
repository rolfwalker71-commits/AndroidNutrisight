package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.runtime.Composable
import ch.rolfwalker.nutrisight.ui.ListScreen

@Composable
fun OnboardingScreen() = ListScreen("Willkommen") { item { androidx.compose.material3.Button(onClick = { ch.rolfwalker.nutrisight.core.Settings.update { it.copy(onboardingDone = true) } }) { androidx.compose.material3.Text("Los") } } }
