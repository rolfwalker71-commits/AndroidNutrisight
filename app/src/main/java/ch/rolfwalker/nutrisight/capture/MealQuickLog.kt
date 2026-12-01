package ch.rolfwalker.nutrisight.capture

import ch.rolfwalker.nutrisight.ai.AIService
import ch.rolfwalker.nutrisight.ai.OpenAIKey
import ch.rolfwalker.nutrisight.ai.UsageService
import ch.rolfwalker.nutrisight.core.MealSource
import ch.rolfwalker.nutrisight.core.MealType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Logs a meal from text alone and saves it (MealQuickLog.swift, used by Siri/shortcuts on iOS). On Android it can be
 * used by shortcuts, notifications or a share target. OpenAI only (no on-device model).
 */
object MealQuickLog {
    data class Outcome(val name: String, val calories: Double)

    class NoEngine : Exception("Dafür braucht es einen OpenAI-Key in den Einstellungen.")

    suspend fun log(text: String): Outcome {
        if (!OpenAIKey.hasKey) throw NoEngine()
        val client = AIService.client()
        val context = withContext(Dispatchers.Main) { AIService.context(null) }
        val result = client.estimate(text, context)
        return withContext(Dispatchers.Main) {
            UsageService.record(result.usage, "text")
            val items = MemoryService.draftItems(result)
            val draft = MealDraft.of(result, MealSource.text, null, items)
            draft.mealType = MealType.suggested()
            val meal = draft.save()
            Outcome(meal.name, meal.totals.calories)
        }
    }
}
