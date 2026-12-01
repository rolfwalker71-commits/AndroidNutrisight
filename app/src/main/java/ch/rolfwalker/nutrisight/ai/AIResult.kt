package ch.rolfwalker.nutrisight.ai

import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.Nutrients

/** One ingredient as returned by the AI (AIItem in AIService.swift). */
data class AIItem(val name: String, val grams: Double, val per100g: Nutrients)

/** Result of a photo or text analysis (AIMealResult). */
data class AIMealResult(
    val name: String,
    val mealType: MealType,
    val confidence: Double,
    val needsPortionInput: Boolean,
    val items: List<AIItem>,
    val notes: String,
    /** Automatic corrections of the plausibility check (shown in the editor). */
    val corrections: List<String> = emptyList(),
    val usage: AIUsage? = null,
)

/** Additional context for the analysis (AIContext). */
data class AIContext(
    val hint: String? = null,
    val plateDiameterCm: Double? = null,
    /** Known foods of the user with typical amount in grams. */
    val knownFoods: List<Pair<String, Double>> = emptyList(),
)

/** Errors of the OpenAI calls (AIError); [message] is the German text shown to the user. */
sealed class AIError(message: String) : Exception(message) {
    class NoKey : AIError("Kein OpenAI-Key hinterlegt. Trage ihn unter Einstellungen ein.")
    class InvalidKey : AIError("Der OpenAI-Key wurde abgelehnt. Bitte prüfe ihn in den Einstellungen.")
    class RateLimited : AIError("OpenAI meldet ein Limit oder fehlendes Guthaben. Bitte später erneut versuchen.")
    class Http(val code: Int, detail: String) : AIError("OpenAI-Fehler $code: $detail")
    class EmptyResponse : AIError("OpenAI hat keine Antwort geliefert.")
    class BadJSON : AIError("Die Antwort der KI war nicht lesbar. Bitte nochmals versuchen.")
    class Network(detail: String) : AIError("Netzwerkfehler: $detail")
}
