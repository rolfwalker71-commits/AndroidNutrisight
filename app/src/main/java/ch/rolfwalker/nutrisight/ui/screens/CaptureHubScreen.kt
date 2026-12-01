package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.runtime.Composable
import ch.rolfwalker.nutrisight.ui.CaptureAction
import ch.rolfwalker.nutrisight.ui.ListScreen

@Composable
fun CaptureHubScreen(initial: CaptureAction, arg: String?, onClose: () -> Unit) = ListScreen("Erfassen") { }
