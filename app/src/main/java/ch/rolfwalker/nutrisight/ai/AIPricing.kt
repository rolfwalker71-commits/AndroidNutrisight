package ch.rolfwalker.nutrisight.ai

import ch.rolfwalker.nutrisight.core.fmt

/** Tokens of one AI call (AIUsage in AIPricing.swift). */
data class AIUsage(val model: String, val promptTokens: Int, val completionTokens: Int) {
    val totalTokens: Int get() = promptTokens + completionTokens
    val costUSD: Double get() = AIPricing.cost(model, promptTokens, completionTokens)
}

/** Approximate prices in USD per 1 M tokens (as of October 2026, please check at OpenAI). */
object AIPricing {
    val perMillion: Map<String, Pair<Double, Double>> = mapOf(
        "gpt-5.5" to (5.00 to 30.00),
        "gpt-5.4" to (2.50 to 15.00),
        "gpt-5.4-mini" to (0.75 to 4.50),
        "gpt-5" to (1.25 to 10.00),
        "gpt-5-mini" to (0.25 to 2.00),
        "gpt-4.1" to (2.00 to 8.00),
        "gpt-4.1-mini" to (0.40 to 1.60),
        "gpt-4o" to (2.50 to 10.00),
        "gpt-4o-mini" to (0.15 to 0.60),
        // Android only: meal images (replaces Image Playground). Text input / image output tokens.
        "gpt-image-1" to (5.00 to 40.00),
    )

    fun cost(model: String, promptTokens: Int, completionTokens: Int): Double {
        val price = perMillion[model] ?: return 0.0
        return promptTokens / 1_000_000.0 * price.first + completionTokens / 1_000_000.0 * price.second
    }

    fun isKnown(model: String) = perMillion.containsKey(model)

    /** «1.4 Rp.» for small amounts, otherwise in francs (1 USD ≈ 1 CHF as a rough approximation). */
    fun format(usd: Double): String {
        val cents = usd * 100
        if (cents < 100) return "ca. ${cents.fmt(if (cents < 10) 1 else 0)} Rp."
        return "ca. ${usd.fmt(2)} Fr."
    }
}
