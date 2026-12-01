package ch.rolfwalker.nutrisight.stats

import ch.rolfwalker.nutrisight.core.AppData
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.fmt
import ch.rolfwalker.nutrisight.data.FoodKey
import java.time.LocalDate
import kotlin.math.abs

/** Review of one week, Monday to Sunday (WeeklyReport.swift). [weekEnd] is exclusive (the next Monday). */
data class WeeklyReport(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val days: List<Day>,
    val goals: Nutrients,
    val waterGoalMl: Double,
    val weightChangeKg: Double?,
    val fastingCompleted: Int,
    val fastingTotal: Int,
    val topFoods: List<String>,
) {
    data class Day(val date: LocalDate, val totals: Nutrients, val logged: Boolean, val waterMl: Double)

    // ---- Evaluation ----

    val loggedDays: List<Day> get() = days.filter { it.logged }
    val averageCalories: Double get() = average { it.calories }
    val averageProtein: Double get() = average { it.protein }
    val averageFiber: Double get() = average { it.fiber }
    val averageWater: Double get() = if (days.isEmpty()) 0.0 else days.sumOf { it.waterMl } / days.size
    val daysInTarget: Int get() = loggedDays.count { abs(it.totals.calories - goals.calories) <= goals.calories * 0.10 }
    val proteinDays: Int get() = loggedDays.count { it.totals.protein >= goals.protein * 0.9 }
    val waterDays: Int get() = days.count { it.waterMl >= waterGoalMl * 0.9 }
    val bestDay: Day? get() = loggedDays.minByOrNull { abs(it.totals.calories - goals.calories) }
    val highestDay: Day? get() = loggedDays.maxByOrNull { it.totals.calories }

    private fun average(value: (Nutrients) -> Double): Double =
        if (loggedDays.isEmpty()) 0.0 else loggedDays.sumOf { value(it.totals) } / loggedDays.size

    val headline: String
        get() {
            val logged = loggedDays.size
            val inTarget = daysInTarget
            return when {
                logged == 0 -> "Keine Einträge in dieser Woche"
                logged in 1..3 -> "Wenig erfasst – die Auswertung ist grob"
                inTarget >= 6 -> "Starke Woche: $inTarget Tage im Ziel"
                inTarget in 4..5 -> "Solide Woche: $inTarget von $logged Tagen im Ziel"
                else -> "Ausbaufähig: $inTarget von $logged Tagen im Ziel"
            }
        }

    /** Short, factual observations for the report. */
    val highlights: List<String>
        get() {
            if (loggedDays.isEmpty()) return emptyList()
            val list = ArrayList<String>()
            val delta = averageCalories - goals.calories
            list += "Ø ${averageCalories.fmt(0)} kcal pro Tag (Ziel ${goals.calories.fmt(0)}, ${if (delta >= 0) "+" else ""}${delta.fmt(0)})."
            list += "Protein im Ziel (≥ 90 %) an $proteinDays von ${loggedDays.size} Tagen, Ø ${averageProtein.fmt(0)} g."
            if (averageFiber < goals.fiber * 0.7) list += "Ballaststoffe im Schnitt nur ${averageFiber.fmt(0)} g (Ziel ${goals.fiber.fmt(0)} g)."
            bestDay?.let { list += "Bester Tag: ${Fmt.weekdayLong(it.date)} mit ${it.totals.calories.fmt(0)} kcal." }
            highestDay?.let { top ->
                if (top.totals.calories > goals.calories * 1.15) list += "Höchster Tag: ${Fmt.weekdayLong(top.date)} mit ${top.totals.calories.fmt(0)} kcal."
            }
            if (waterGoalMl > 0) list += "Wasserziel an $waterDays von 7 Tagen erreicht (Ø ${(averageWater / 1000).fmt(1)} l)."
            weightChangeKg?.let { w -> list += "Gewicht: ${if (w >= 0) "+" else ""}${w.fmt(1)} kg gegenüber Wochenbeginn." }
            if (fastingTotal > 0) list += "Fasten: $fastingCompleted von $fastingTotal Phasen geschafft."
            if (topFoods.isNotEmpty()) list += "Häufigste Lebensmittel: ${topFoods.joinToString(", ")}."
            return list
        }

    companion object {
        /** Last complete week (Monday to Sunday) before [reference]: start Monday, end = Monday of [reference]'s week. */
        fun lastFullWeek(reference: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> {
            val thisWeek = Days.weekStart(reference)
            return thisWeek.minusDays(7) to thisWeek
        }

        fun build(goals: Nutrients, waterGoalMl: Double, weekStart: LocalDate, weekEnd: LocalDate, data: AppData = Store.data): WeeklyReport {
            val meals = data.meals.filter { !it.day.isBefore(weekStart) && it.day.isBefore(weekEnd) }.sortedBy { it.date }
            val grouped = meals.groupBy { it.day }
            val waterByDay = data.water.groupBy { Days.of(it.date) }
            val days = (0 until 7).map { offset ->
                val day = weekStart.plusDays(offset.toLong())
                val list = grouped[day].orEmpty()
                Day(day, Journal.totals(list), list.isNotEmpty(), waterByDay[day].orEmpty().sumOf { it.ml })
            }

            // Weight change: last value of the week against the last value before it
            val startMs = Days.startMs(weekStart)
            val endMs = Days.startMs(weekEnd)
            val weights = data.weights.filter { it.date < endMs }.sortedBy { it.date }
            val inWeek = weights.filter { it.date >= startMs }
            val before = weights.lastOrNull { it.date < startMs } ?: inWeek.firstOrNull()
            val lastInWeek = inWeek.lastOrNull()
            val weightChange = if (lastInWeek != null && before != null && lastInWeek.id != before.id) lastInWeek.kg - before.kg else null

            val fasts = data.fasting.filter { it.start in startMs until endMs }
            val completed = fasts.count { (it.end - it.start) >= it.goalHours * 3_600_000.0 * 0.98 }

            val counts = LinkedHashMap<String, Pair<String, Int>>()
            for (meal in meals) for (item in meal.items) {
                val key = FoodKey.make(item.name)
                if (key.isEmpty()) continue
                counts[key] = item.name to ((counts[key]?.second ?: 0) + 1)
            }
            val top = counts.values.sortedByDescending { it.second }.take(3).map { it.first }

            return WeeklyReport(weekStart, weekEnd, days, goals, waterGoalMl, weightChange, completed, fasts.size, top)
        }
    }
}
