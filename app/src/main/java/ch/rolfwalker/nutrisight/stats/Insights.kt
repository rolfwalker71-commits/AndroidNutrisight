package ch.rolfwalker.nutrisight.stats

import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.FastingRecord
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.GoalMode
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.data.SwissFoodDB
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

private const val DAY_MS = 86_400_000.0
private const val HOUR_MS = 3_600_000.0

// ---- Adaptive calorie need ------------------------------------------------------------------------------------------

data class AdaptiveEstimate(
    val tdee: Double,
    val averageIntake: Double,
    val weightChangePerWeek: Double,
    val loggedDays: Int,
    val weighIns: Int,
    val confidence: Confidence,
) {
    enum class Confidence { medium, high }
}

/**
 * Estimates the real calorie need from the weight trend and logged intake (Insights.swift):
 * need = Ø intake − weight change per day × 7'700 kcal/kg.
 */
object AdaptiveTDEE {
    const val KCAL_PER_KG = 7700.0

    /** [dailyKcal]: (day start epoch ms, kcal); [weights]: (epoch ms, kg). */
    fun estimate(
        dailyKcal: List<Pair<Long, Double>>,
        weights: List<Pair<Long, Double>>,
        windowDays: Int = 28,
        now: Long = System.currentTimeMillis(),
    ): AdaptiveEstimate? {
        val start = Fmt.zdt(now).minusDays(windowDays.toLong()).toInstant().toEpochMilli()
        val days = dailyKcal.filter { it.first in start..now && it.second > 300 }
        val points = weights.filter { it.first in start..now }.sortedBy { it.first }
        if (days.size < 12 || points.size < 4) return null
        val first = points.first().first
        val last = points.last().first
        if (last - first < 10 * DAY_MS) return null

        // Linear regression kg ~ days
        val xs = points.map { (it.first - first) / DAY_MS }
        val ys = points.map { it.second }
        val n = points.size.toDouble()
        val meanX = xs.sum() / n
        val meanY = ys.sum() / n
        val denom = xs.sumOf { (it - meanX) * (it - meanX) }
        if (denom <= 0) return null
        val slope = xs.indices.sumOf { (xs[it] - meanX) * (ys[it] - meanY) } / denom // kg per day
        if (abs(slope) >= 0.3) return null

        val intake = days.sumOf { it.second } / days.size
        val tdee = intake - slope * KCAL_PER_KG
        if (tdee !in 1000.0..6000.0) return null

        val high = points.size >= 8 && last - first >= 14 * DAY_MS && days.size >= 16
        return AdaptiveEstimate(tdee, intake, slope * 7, days.size, points.size,
            if (high) AdaptiveEstimate.Confidence.high else AdaptiveEstimate.Confidence.medium)
    }

    /** Same with logged days as dates. */
    fun estimateByDay(dailyKcal: List<Pair<LocalDate, Double>>, weights: List<Pair<Long, Double>>, now: Long = System.currentTimeMillis()) =
        estimate(dailyKcal.map { Days.startMs(it.first) to it.second }, weights, now = now)

    /** Calorie goal for the chosen mode from a need. */
    fun goal(tdee: Double, mode: GoalMode): Double {
        val factor = when (mode) { GoalMode.lose -> 0.85; GoalMode.maintain -> 1.0; GoalMode.gain -> 1.10 }
        return max(1200.0, (tdee * factor / 10).roundToLong() * 10.0)
    }
}

// ---- Nutrient gaps --------------------------------------------------------------------------------------------------

data class NutrientGap(val kind: NutrientKind, val percentOfGoal: Double, val sources: List<Source>) {
    data class Source(val name: String, val amountPer100g: Double?)
}

object NutrientGaps {
    /** Nutrients where a shortage (not an excess) is the problem. */
    val tracked = listOf(
        NutrientKind.fiber, NutrientKind.potassium, NutrientKind.vitaminA, NutrientKind.vitaminC,
        NutrientKind.vitaminD, NutrientKind.calcium, NutrientKind.iron, NutrientKind.protein,
    )

    /** Common sources (Swiss context); amounts are looked up in the food composition database. */
    val sources: Map<NutrientKind, List<String>> = mapOf(
        NutrientKind.iron to listOf("Linsen", "Kichererbsen", "Rindfleisch", "Spinat", "Haferflocken", "Kürbiskerne"),
        NutrientKind.calcium to listOf("Emmentaler", "Joghurt", "Milch", "Federkohl", "Brokkoli", "Mandeln"),
        NutrientKind.vitaminD to listOf("Lachs", "Forelle", "Hühnerei", "Champignons", "Thunfisch"),
        NutrientKind.vitaminC to listOf("Peperoni", "Orange", "Kiwi", "Brokkoli", "Erdbeeren"),
        NutrientKind.vitaminA to listOf("Karotte", "Süsskartoffel", "Spinat", "Hühnerei"),
        NutrientKind.potassium to listOf("Banane", "Kartoffel", "Avocado", "Spinat", "Weisse Bohnen"),
        NutrientKind.fiber to listOf("Haferflocken", "Linsen", "Vollkornbrot", "Himbeeren", "Erbsen"),
        NutrientKind.protein to listOf("Quark", "Hühnerei", "Poulet", "Thunfisch", "Linsen"),
    )

    fun analyze(average: Nutrients, goals: Nutrients, threshold: Double = 0.7, lookup: Boolean = true): List<NutrientGap> =
        tracked.mapNotNull { kind ->
            val goal = goals[kind]
            if (goal <= 0) return@mapNotNull null
            val percent = average[kind] / goal
            if (percent >= threshold) return@mapNotNull null
            NutrientGap(kind, percent, if (lookup) resolveSources(kind) else emptyList())
        }.sortedBy { it.percentOfGoal }

    private fun resolveSources(kind: NutrientKind): List<NutrientGap.Source> =
        sources[kind].orEmpty().map { name ->
            val food = SwissFoodDB.search(name, limit = 1).firstOrNull()
            NutrientGap.Source(name, food?.per100g?.get(kind))
        }
}

// ---- Sleep and eating -----------------------------------------------------------------------------------------------

data class SleepInsight(val shortNightIntake: Double, val normalNightIntake: Double, val shortNights: Int, val normalNights: Int) {
    val difference: Double get() = shortNightIntake - normalNightIntake
}

object SleepAnalysis {
    /** Compares intake on days after short (< 6.5 h) and restful nights (≥ 7 h). */
    fun compare(sleepHours: Map<LocalDate, Double>, dailyKcal: Map<LocalDate, Double>): SleepInsight? {
        val short = ArrayList<Double>()
        val normal = ArrayList<Double>()
        for ((day, hours) in sleepHours) {
            val kcal = dailyKcal[day] ?: continue
            if (kcal <= 300) continue
            if (hours < 6.5) short += kcal else if (hours >= 7) normal += kcal
        }
        if (short.size < 3 || normal.size < 3) return null
        return SleepInsight(short.average(), normal.average(), short.size, normal.size)
    }
}

// ---- Fasting statistics ---------------------------------------------------------------------------------------------

data class FastingSummary(
    val count: Int,
    val completed: Int,
    val averageHours: Double,
    val longestHours: Double,
    /** Consecutive completed phases, starting from the latest. */
    val streak: Int = 0,
) {
    val successRate: Double get() = if (count > 0) completed.toDouble() / count else 0.0

    companion object {
        private fun reached(r: FastingRecord) = (r.end - r.start) >= r.goalHours * HOUR_MS * 0.98

        fun make(records: List<FastingRecord>): FastingSummary? {
            if (records.isEmpty()) return null
            val hours = records.map { (it.end - it.start) / HOUR_MS }
            val completed = records.count { reached(it) }
            var streak = 0
            for (r in records.sortedByDescending { it.end }) {
                if (!reached(r)) break
                streak++
            }
            return FastingSummary(records.size, completed, hours.average(), hours.max(), streak)
        }
    }
}

// ---- Fasting and eating ---------------------------------------------------------------------------------------------

data class FastingIntakeInsight(val afterGoalIntake: Double, val otherIntake: Double, val afterGoalDays: Int, val otherDays: Int) {
    val difference: Double get() = afterGoalIntake - otherIntake
}

object FastingAnalysis {
    /** Compares intake on days after a reached fasting goal with days after a fast ended early. */
    fun compare(records: List<FastingRecord>, dailyKcal: Map<LocalDate, Double>): FastingIntakeInsight? {
        val reached = ArrayList<Double>()
        val other = ArrayList<Double>()
        for (r in records) {
            val kcal = dailyKcal[Days.of(r.end)] ?: continue
            if (kcal <= 300) continue
            if ((r.end - r.start) >= r.goalHours * HOUR_MS * 0.98) reached += kcal else other += kcal
        }
        if (reached.size < 3 || other.size < 3) return null
        return FastingIntakeInsight(reached.average(), other.average(), reached.size, other.size)
    }
}
