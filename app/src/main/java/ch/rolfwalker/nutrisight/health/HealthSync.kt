package ch.rolfwalker.nutrisight.health

import android.content.Context

/**
 * Health Connect access used by Body, Onboarding and Settings (HealthSync.swift + HealthKitManager).
 * CONTRACT STUB – the Health Connect port replaces the bodies; signatures must stay.
 * Writing meals/water/weight happens automatically through a SyncCoordinator hook (no calls needed elsewhere).
 */
object HealthSync {
    /** Health Connect installed and usable on this device. */
    fun isAvailable(context: Context): Boolean = false

    /** Asks for permissions (via [HealthPermissionLauncher] in the activity), reads today. True when granted. */
    suspend fun connect(context: Context): Boolean = false

    /** Body data from Health Connect into the profile (height, weight, …). */
    suspend fun importProfile(context: Context) {}

    /** Weights of the last [days] days into the Store (fromHealth = true). */
    suspend fun importWeights(context: Context, days: Int = 365) {}

    /** Adds a weight in the Store (and Health Connect when writing is on), updates the profile weight. */
    suspend fun addWeight(context: Context, kg: Double, date: Long = System.currentTimeMillis()) {
        ch.rolfwalker.nutrisight.core.Store.addWeight(kg, date)
    }

    /** Reads today's activity, steps, basal energy, resting heart rate, body fat, workouts into HealthState. */
    suspend fun refreshToday(context: Context) {}

    /** Active kcal burnt on [day] (HealthKitManager.activeKcal(on:)). */
    suspend fun activeKcal(context: Context, day: java.time.LocalDate): Double = 0.0

    /** Sleep hours per night (key = day the night ends) for the last [days] days (HealthKitManager.sleepHours). */
    suspend fun sleepHours(context: Context, days: Int): Map<java.time.LocalDate, Double> = emptyMap()
}
