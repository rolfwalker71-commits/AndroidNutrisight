package ch.rolfwalker.nutrisight.health

import android.content.Context
import ch.rolfwalker.nutrisight.core.HealthState
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.WeightEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Health Connect access used by Body, Onboarding and Settings (HealthSync.swift + HealthKitManager).
 * Writing meals/water/weight happens automatically through a SyncCoordinator hook ([HealthWriter], no calls needed elsewhere).
 * Store and Settings are always changed on the main thread.
 */
object HealthSync {
    /** Health Connect installed and usable on this device. */
    fun isAvailable(context: Context): Boolean = HealthConnect.isAvailable(context)

    /**
     * Asks for permissions (Health Connect permission screen via [HealthPermissionActivity]), turns reading and writing on,
     * takes over profile and weights and reads today. True when at least one permission was granted.
     */
    suspend fun connect(context: Context): Boolean {
        val ctx = context.applicationContext
        if (!isAvailable(ctx)) {
            withContext(Dispatchers.Main) { HealthState.lastError = "Health Connect ist auf diesem Gerät nicht verfügbar." }
            return false
        }
        val granted = HealthConnect.requestPermissions(ctx)
        val any = granted.any { it in HealthConnect.readPermissions || it in HealthConnect.writePermissions }
        if (!any) return false
        withContext(Dispatchers.Main) {
            HealthState.lastError = null
            Settings.update { it.copy(healthReadEnabled = true, healthWriteEnabled = true) }
        }
        HealthModule.scheduleBackground(ctx)
        importProfile(ctx)
        importWeights(ctx, 365)
        refreshToday(ctx)
        return true
    }

    /** Body data from Health Connect into the profile (height; weight only when none is set). Sex and birth year do not exist there. */
    suspend fun importProfile(context: Context) {
        val profile = HealthReader.profile(context.applicationContext)
        withContext(Dispatchers.Main) {
            Settings.update { d ->
                var n = d
                profile.heightCm?.takeIf { it > 50 }?.let { n = n.copy(heightCm = it.roundToLong().toDouble()) }
                profile.weightKg?.let { w -> if (n.weightKg == null) n = n.copy(weightKg = (w * 10).roundToLong() / 10.0) }
                n
            }
            Settings.recalculateGoalsIfNeeded()
        }
    }

    /** Weights of the last [days] days into the Store (fromHealth = true), duplicates skipped. */
    suspend fun importWeights(context: Context, days: Int = 365) {
        val samples = HealthReader.weightSamples(context.applicationContext, days)
        if (samples.isEmpty()) return
        withContext(Dispatchers.Main) {
            val existing = Store.data.weights
            val new = mutableListOf<WeightEntry>()
            for (s in samples) {
                val duplicate = (existing + new).any { abs(it.date - s.date) < 120_000 && abs(it.kg - s.kg) < 0.06 }
                if (!duplicate) new += WeightEntry(date = s.date, kg = (s.kg * 10).roundToLong() / 10.0, fromHealth = true)
            }
            if (new.isNotEmpty()) Store.edit { it.copy(weights = it.weights + new) }
            takeOverLatestWeight()
        }
    }

    /** Adds a weight in the Store (written to Health Connect by the sync hook when writing is on), updates the profile weight. */
    suspend fun addWeight(context: Context, kg: Double, date: Long = System.currentTimeMillis()) {
        withContext(Dispatchers.Main) {
            Store.addWeight(kg, date)
            takeOverLatestWeight()
        }
    }

    private fun takeOverLatestWeight() {
        val latest = Store.latestWeight ?: return
        Settings.update { it.copy(weightKg = latest.kg) }
        Settings.recalculateGoalsIfNeeded()
    }

    /** Reads today's activity, steps, basal energy, resting heart rate, body fat, workouts, sleep into HealthState. */
    suspend fun refreshToday(context: Context) {
        if (!isAvailable(context)) return
        val t = HealthReader.today(context.applicationContext)
        withContext(Dispatchers.Main) {
            HealthState.todayActiveKcal = t.activeKcal
            HealthState.todaySteps = t.steps
            HealthState.todayBasalKcal = t.basalKcal
            HealthState.restingHeartRate = t.restingHeartRate
            HealthState.bodyFatPercent = t.bodyFatPercent
            HealthState.workoutsLast7Days = t.workoutsLast7Days
            HealthState.lastSleepHours = t.lastSleepHours
            HealthState.refreshedAt = System.currentTimeMillis()
        }
    }

    /** Active kcal burnt on [day] (HealthKitManager.activeKcal(on:)). */
    suspend fun activeKcal(context: Context, day: java.time.LocalDate): Double = HealthReader.activeKcal(context.applicationContext, day)

    /** Sleep hours per night (key = day the night ends) for the last [days] days (HealthKitManager.sleepHours). */
    suspend fun sleepHours(context: Context, days: Int): Map<java.time.LocalDate, Double> = HealthReader.sleepHours(context.applicationContext, days)
}
