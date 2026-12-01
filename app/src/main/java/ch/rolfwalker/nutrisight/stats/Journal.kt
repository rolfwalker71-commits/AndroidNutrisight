package ch.rolfwalker.nutrisight.stats

import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.sumNutrients
import java.time.LocalDate

/** Queries and evaluations over the journal (Journal.swift), on top of [Store]. */
object Journal {
    data class DayTotals(val date: LocalDate, val totals: Nutrients, val logged: Boolean)

    fun meals(day: LocalDate): List<Meal> = Store.meals(day)
    fun meals(from: LocalDate, toExclusive: LocalDate): List<Meal> = Store.meals(from, toExclusive)
    fun waterMl(day: LocalDate): Double = Store.waterMl(day)

    fun totals(meals: List<Meal>): Nutrients = meals.sumNutrients { it.totals }

    /** Totals per day (including empty days) for the last [days] days up to [end]. */
    fun dailyTotals(days: Int, end: LocalDate = LocalDate.now(), meals: List<Meal> = Store.data.meals): List<DayTotals> {
        val start = end.minusDays((days - 1).toLong())
        val grouped = meals.filter { !it.day.isBefore(start) && !it.day.isAfter(end) }.groupBy { it.day }
        return (0 until days).map { offset ->
            val day = start.plusDays(offset.toLong())
            val list = grouped[day].orEmpty()
            DayTotals(day, totals(list), list.isNotEmpty())
        }
    }

    /** kcal per logged day, sorted by date (only days with meals). */
    fun dailyKcal(meals: List<Meal>): List<Pair<LocalDate, Double>> =
        meals.groupBy { it.day }.map { (day, list) -> day to totals(list).calories }.sortedBy { it.first }

    /** Consecutive days with entries (today counts once something is logged). */
    fun streak(): Int {
        val days = dailyTotals(120)
        var count = 0
        var index = days.size - 1
        if (days.lastOrNull()?.logged == false) index -= 1 // today still empty → keep the streak
        while (index >= 0 && days[index].logged) { count++; index-- }
        return count
    }
}
