package ch.rolfwalker.nutrisight.ai

import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.fmt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Checks AI values for plausibility and corrects obvious outliers (NutritionValidator.swift).
 * Corrections are shown to the user so nothing is changed silently.
 */
object NutritionValidator {
    data class Result(val items: List<AIItem>, val corrections: List<String>)

    fun validate(input: List<AIItem>): Result {
        val corrections = mutableListOf<String>()
        val items = input.map { original ->
            var grams = original.grams
            val label = "«${original.name}»"
            val a = original.per100g.toArray()
            fun g(k: NutrientKind) = a[k.ordinal]
            fun s(k: NutrientKind, v: Double) { a[k.ordinal] = v }

            // Negative values do not exist
            for (i in a.indices) a[i] = max(0.0, a[i])

            // Amount within sensible limits
            if (grams > 3000) {
                corrections += "Menge von $label auf 3 kg begrenzt (war ${grams.fmt(0)} g)."
                grams = 3000.0
            }

            // Macros must not exceed 100 g per 100 g
            val macroSum = g(NutrientKind.protein) + g(NutrientKind.carbs) + g(NutrientKind.fat)
            if (macroSum > 105) {
                val factor = 100 / macroSum
                for (k in listOf(NutrientKind.protein, NutrientKind.carbs, NutrientKind.fat, NutrientKind.fiber, NutrientKind.sugar, NutrientKind.saturatedFat)) {
                    s(k, g(k) * factor)
                }
                corrections += "Makros von $label ergaben über 100 g pro 100 g und wurden herunterskaliert."
            }

            // Parts must not exceed their total
            if (g(NutrientKind.sugar) > g(NutrientKind.carbs)) s(NutrientKind.sugar, g(NutrientKind.carbs))
            if (g(NutrientKind.fiber) > g(NutrientKind.carbs)) s(NutrientKind.fiber, g(NutrientKind.carbs))
            if (g(NutrientKind.saturatedFat) > g(NutrientKind.fat)) s(NutrientKind.saturatedFat, g(NutrientKind.fat))

            // Calories must match the macros (tolerance for fiber, alcohol, rounding)
            val macroKcal = g(NutrientKind.protein) * 4 + g(NutrientKind.carbs) * 4 + g(NutrientKind.fat) * 9
            if (g(NutrientKind.calories) > 900) {
                corrections += "Kalorien von $label auf 900 kcal pro 100 g begrenzt (war ${g(NutrientKind.calories).fmt(0)})."
                s(NutrientKind.calories, 900.0)
            }
            val kcal = g(NutrientKind.calories)
            val high = max(kcal, macroKcal)
            if (high > 20 && abs(kcal - macroKcal) / high > 0.30) {
                val adjusted = ((kcal + macroKcal) / 2).roundToLong().toDouble()
                corrections += "Kalorien von $label passten nicht zu den Makros und wurden von ${kcal.fmt(0)} auf ${adjusted.fmt(0)} kcal pro 100 g angeglichen."
                s(NutrientKind.calories, adjusted)
            }

            // Sodium: pure salt contains about 39 g sodium per 100 g
            if (g(NutrientKind.sodium) > 40_000) s(NutrientKind.sodium, 40_000.0)

            original.copy(grams = grams, per100g = ch.rolfwalker.nutrisight.core.Nutrients(a))
        }
        return Result(items, corrections)
    }
}
