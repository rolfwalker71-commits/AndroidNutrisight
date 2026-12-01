package ch.rolfwalker.nutrisight.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * Today's values read from Health Connect (HealthKitManager's published values on iOS). Filled by the health module,
 * read by Today, Body, widgets. All 0/null when Health Connect is off or unavailable.
 */
object HealthState {
    var todayActiveKcal by mutableDoubleStateOf(0.0)
    var todaySteps by mutableDoubleStateOf(0.0)
    var todayBasalKcal by mutableDoubleStateOf(0.0)
    var restingHeartRate by mutableStateOf<Double?>(null)
    var bodyFatPercent by mutableStateOf<Double?>(null)
    var lastSleepHours by mutableStateOf<Double?>(null)
    var workoutsLast7Days by mutableIntStateOf(0)
    var lastError by mutableStateOf<String?>(null)
    /** Set when Health Connect values were read the last time (epoch ms). */
    var refreshedAt by mutableStateOf<Long?>(null)
}

/**
 * Daily status shared by Today, widgets and notifications (SnapshotService.refresh on iOS): consumed, goals
 * (with dynamic daily budget), activity bonus, budget, water, streak.
 */
data class DayStatus(
    val date: LocalDate,
    val consumed: Nutrients,
    val goals: Nutrients,
    val activityBonus: Double,
    val waterMl: Double,
    val waterGoalMl: Double,
    val meals: List<Meal>,
    val streak: Int,
    val weightKg: Double?,
) {
    val budget: Double get() = goals.calories + activityBonus
    val remaining: Double get() = budget - consumed.calories
    val progress: Double get() = if (budget > 0) consumed.calories / budget else 0.0

    companion object {
        fun bonus(s: SettingsData = Settings.data): Double =
            if (s.activityBonusEnabled) HealthState.todayActiveKcal * s.activityBonusPercent / 100 else 0.0

        /** Goals for [day], with the dynamic daily budget applied when enabled (only for today's week). */
        fun goals(day: LocalDate = LocalDate.now(), s: SettingsData = Settings.data): Nutrients {
            var goals = s.goals
            if (s.dynamicDailyBudget) {
                val start = Days.weekStart(day)
                val weekMeals = Store.meals(start, start.plusDays(7))
                val week = WeekBudget.make(day, LocalDate.now(), WeekBudget.kcalByDay(weekMeals), goals.calories, bonus(s))
                goals = goals.with(NutrientKind.calories, week.dynamicToday.roundToLong().toDouble())
            }
            return goals
        }

        fun of(day: LocalDate = LocalDate.now()): DayStatus {
            val s = Settings.data
            val meals = Store.meals(day)
            val isToday = day == LocalDate.now()
            return DayStatus(
                date = day,
                consumed = meals.sumNutrients { it.totals },
                goals = goals(day, s),
                activityBonus = if (isToday) bonus(s).roundToLong().toDouble() else 0.0,
                waterMl = Store.waterMl(day),
                waterGoalMl = s.waterGoalMl,
                meals = meals,
                streak = Store.streak(),
                weightKg = Store.latestWeight?.kg ?: s.weightKg,
            )
        }
    }
}
