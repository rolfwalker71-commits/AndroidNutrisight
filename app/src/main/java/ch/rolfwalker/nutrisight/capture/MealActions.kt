package ch.rolfwalker.nutrisight.capture

import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.MealSource
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.WaterEntry
import ch.rolfwalker.nutrisight.core.newId

/**
 * Meal actions used from several screens and from widgets/tiles (MealActions.swift). Health Connect writes and
 * widget refreshes happen through SyncCoordinator after the Store change.
 *
 * [onMealSaved] is set by the capture module (MealDraft.save side effects: learn into memory, end fasting).
 */
object MealActions {
    /** Hooks run after a meal was saved (memory learning, fasting "meal logged"). Set by feature modules. */
    val onMealSaved = mutableListOf<(Meal) -> Unit>()

    /**
     * True while [onMealSaved] hooks run for a meal that did not exist before (iOS only learns / ends a fast for
     * new meals, not for edits). Hooks can read it.
     */
    var savingNewMeal: Boolean = false
        private set

    fun save(meal: Meal, photo: ByteArray? = null) {
        val isNew = Store.meal(meal.id) == null
        Store.upsertMeal(meal, photo)
        savingNewMeal = isNew
        try {
            onMealSaved.forEach { runCatching { it(meal) } }
        } finally {
            savingNewMeal = false
        }
    }

    fun delete(meal: Meal) = Store.deleteMeal(meal.id)

    /** Log the meal again for "now" (favourites, "eaten again"). */
    fun relog(meal: Meal, at: Long = Days.now()): Meal {
        val hour = Days.at(Days.of(at), 0, 0).let { java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).hour }
        val copy = meal.copy(
            id = newId(), date = at, mealType = MealType.suggested(hour), source = MealSource.favorite, isFavorite = false,
            hasPhoto = false, items = meal.items.map { it.copy(id = newId()) },
        )
        val photo = if (meal.hasPhoto) Store.photoBytes(meal.id) else null
        save(copy, photo)
        return copy
    }

    fun addWater(ml: Double): WaterEntry = Store.addWater(ml)

    fun delete(water: WaterEntry) = Store.deleteWater(water.id)
}
