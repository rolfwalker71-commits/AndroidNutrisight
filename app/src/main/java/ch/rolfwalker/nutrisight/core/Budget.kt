package ch.rolfwalker.nutrisight.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/** Calorie need (Mifflin-St Jeor) and derived daily goals (TDEE.swift). */
object TDEE {
    fun age(birthYear: Int): Int = (LocalDate.now().year - birthYear).coerceIn(15, 100)

    fun bmr(sex: Sex, heightCm: Double, weightKg: Double, birthYear: Int): Double {
        val base = 10 * weightKg + 6.25 * heightCm - 5 * age(birthYear)
        return if (sex == Sex.male) base + 5 else base - 161
    }

    fun tdee(sex: Sex, heightCm: Double, weightKg: Double, birthYear: Int, activity: ActivityLevel) =
        bmr(sex, heightCm, weightKg, birthYear) * activity.factor

    private fun r(x: Double) = x.roundToLong().toDouble()

    fun goals(sex: Sex, heightCm: Double, weightKg: Double, birthYear: Int, activity: ActivityLevel, mode: GoalMode): Nutrients {
        val total = tdee(sex, heightCm, weightKg, birthYear, activity)
        val factor = when (mode) { GoalMode.lose -> 0.85; GoalMode.maintain -> 1.0; GoalMode.gain -> 1.10 }
        val calories = max(1200.0, r(total * factor / 10) * 10)
        val proteinPerKg = if (mode == GoalMode.maintain) 1.8 else 2.0
        val protein = max(40.0, r(weightKg * proteinPerKg))
        val fat = max(30.0, r(calories * 0.27 / 9))
        val carbs = max(50.0, r((calories - protein * 4 - fat * 9) / 4))
        val male = sex == Sex.male
        return Nutrients.of(
            calories = calories, protein = protein, carbs = carbs, fat = fat,
            fiber = max(20.0, r(calories / 1000 * 14)),
            sugar = max(20.0, r(calories * 0.1 / 4)),
            saturatedFat = r(calories * 0.10 / 9),
            sodium = 2300.0,
            potassium = if (male) 3400.0 else 2600.0,
            vitaminA = if (male) 900.0 else 700.0,
            vitaminC = if (male) 90.0 else 75.0,
            vitaminD = 20.0,
            calcium = 1000.0,
            iron = if (male) 8.0 else 18.0,
        )
    }
}

/** Weekly budget next to the daily budget, Monday to Sunday (WeekBudget.swift). */
data class WeekBudget(
    val days: List<Day>,
    /** Daily goal in kcal (without activity bonus). */
    val goalPerDay: Double,
    val bonusToday: Double,
    /** 7 daily goals plus today's bonus. */
    val budget: Double,
    val consumed: Double,
    val remaining: Double,
    /** Days until and including Sunday, today included (0 when the week is over). */
    val remainingDays: Int,
    /** Today's budget when the rest of the week is spread evenly (without bonus, 70–130 % of the daily goal). */
    val dynamicToday: Double,
) {
    data class Day(val date: LocalDate, val kcal: Double, val isToday: Boolean, val isFuture: Boolean)

    val weekStart: LocalDate get() = days.first().date
    val weekEnd: LocalDate get() = days.last().date
    val restPerDay: Double? get() = if (remainingDays > 0) remaining / remainingDays else null

    companion object {
        const val MIN_FACTOR = 0.7
        const val MAX_FACTOR = 1.3

        fun make(reference: LocalDate, today: LocalDate = LocalDate.now(), kcalByDay: Map<LocalDate, Double>, goalPerDay: Double, bonusToday: Double): WeekBudget {
            val start = Days.weekStart(reference)
            val days = (0..6).map { o ->
                val d = start.plusDays(o.toLong())
                Day(d, kcalByDay[d] ?: 0.0, d == today, d.isAfter(today))
            }
            val consumed = days.sumOf { it.kcal }
            val inCurrentWeek = days.any { it.date == today }
            val bonus = if (inCurrentWeek) bonusToday else 0.0
            val budget = goalPerDay * 7 + bonus
            val remainingDays = if (inCurrentWeek) days.count { !it.date.isBefore(today) } else 0
            val beforeToday = days.filter { it.date.isBefore(today) }.sumOf { it.kcal }
            var dynamic = goalPerDay
            if (remainingDays > 0) {
                dynamic = (goalPerDay * 7 - beforeToday) / remainingDays
                dynamic = min(max(dynamic, goalPerDay * MIN_FACTOR), goalPerDay * MAX_FACTOR)
            }
            return WeekBudget(days, goalPerDay, bonus, budget, consumed, budget - consumed, remainingDays, dynamic)
        }

        fun kcalByDay(meals: List<Meal>): Map<LocalDate, Double> =
            meals.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.totals.calories } }
    }
}
