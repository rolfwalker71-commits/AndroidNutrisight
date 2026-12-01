package ch.rolfwalker.nutrisight.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ch.rolfwalker.nutrisight.capture.MealDraft
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.ui.EmptyState
import ch.rolfwalker.nutrisight.ui.ListScreen
import ch.rolfwalker.nutrisight.ui.LocalNav
import ch.rolfwalker.nutrisight.ui.screens.capture.MealEditorContent

/** Edit an existing meal (MealEditorView with MealDraft(meal:)). Pushed with LocalNav; saving or deleting pops back. */
@Composable
fun MealEditorScreen(mealId: String) {
    val nav = LocalNav.current
    val draft = remember(mealId) { Store.meal(mealId)?.let(MealDraft::of) }
    if (draft == null) {
        ListScreen("Bearbeiten") { item { EmptyState(Icons.Filled.Restaurant, "Mahlzeit nicht gefunden") } }
        return
    }
    MealEditorContent(draft, onFinish = { nav.pop() })
}
