package ch.rolfwalker.nutrisight.capture

import ch.rolfwalker.nutrisight.ai.AIMealResult
import ch.rolfwalker.nutrisight.core.FoodMemory
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.data.FoodKey
import ch.rolfwalker.nutrisight.data.SwissFoodDB

/**
 * Learns from confirmed meals (typical amounts, checked nutrients) and applies it to new AI results
 * (MemoryService.swift). Main thread (Store).
 */
object MemoryService {
    // ---- Apply ----------------------------------------------------------------------------------------------------

    fun find(name: String): FoodMemory? {
        val key = FoodKey.make(name)
        if (key.isEmpty()) return null
        return Store.data.memory.firstOrNull { FoodKey.matches(it.key, key) }
    }

    /** Turns an AI result into draft items and replaces values by confirmed knowledge. */
    fun draftItems(result: AIMealResult): List<DraftItem> {
        val memories = Store.data.memory
        return result.items.map { ai ->
            var item = DraftItem.of(ai)
            val key = FoodKey.make(ai.name)
            val memory = memories.firstOrNull { FoodKey.matches(it.key, key) } ?: return@map applySwiss(item)
            if (memory.hasVerifiedNutrients) {
                item = item.copy(per100g = memory.per100g, aiPer100g = memory.per100g, origin = ItemOrigin.memory)
            } else {
                item = applySwiss(item)
            }
            // With an uncertain amount prefer the user's own typical portion
            if (memory.useCount >= 2 && (result.needsPortionInput || result.confidence < 0.6)) {
                item = item.copy(grams = Math.round(memory.typicalGrams).toDouble(), origin = ItemOrigin.memory)
            }
            item
        }
    }

    /** Replaces AI nutrients by the official values of the Swiss food composition database when the name matches exactly. */
    private fun applySwiss(item: DraftItem): DraftItem {
        if (item.origin != ItemOrigin.ai) return item
        val food = SwissFoodDB.exactMatch(item.name) ?: return item
        return item.copy(per100g = food.per100g, aiPer100g = food.per100g, origin = ItemOrigin.blv)
    }

    /** Most frequent known foods for the AI prompt. */
    fun knownFoods(limit: Int = 15): List<Pair<String, Double>> =
        Store.data.memory.filter { it.useCount >= 2 }.sortedByDescending { it.useCount }.take(limit)
            .map { it.name to Math.round(it.typicalGrams).toDouble() }

    // ---- Learn ----------------------------------------------------------------------------------------------------

    /** Items of new meals that are being saved (meal id → draft items with origin), consumed by [onMealSaved]. */
    private val pending = HashMap<String, List<DraftItem>>()

    /** Called by MealDraft.save for new meals right before MealActions.save. */
    fun expect(mealId: String, items: List<DraftItem>) { pending[mealId] = items }

    /** MealActions.onMealSaved hook: learns only from meals saved through a new draft (like iOS). */
    fun onMealSaved(meal: Meal) {
        val items = pending.remove(meal.id) ?: return
        learn(items)
    }

    fun learn(items: List<DraftItem>) {
        for (item in items) {
            val key = FoodKey.make(item.name)
            if (key.isEmpty() || item.grams < 1 || item.grams > 3000) continue
            val verified = item.origin == ItemOrigin.manual || item.origin == ItemOrigin.database ||
                item.origin == ItemOrigin.blv || item.nutrientsEdited
            val memory = Store.data.memory.firstOrNull { FoodKey.matches(it.key, key) }
            if (memory != null) {
                var m = memory.copy(
                    typicalGrams = memory.typicalGrams * 0.65 + item.grams * 0.35,
                    useCount = memory.useCount + 1,
                    updatedAt = System.currentTimeMillis(),
                )
                if (verified) m = m.copy(per100g = item.per100g, hasVerifiedNutrients = true)
                Store.upsertMemory(m)
            } else {
                var m = FoodMemory(key = key, name = item.name, typicalGrams = item.grams, useCount = 1)
                if (verified) m = m.copy(per100g = item.per100g, hasVerifiedNutrients = true)
                Store.upsertMemory(m)
            }
        }
    }

    fun delete(memory: FoodMemory) = Store.edit(notify = false) { d -> d.copy(memory = d.memory.filterNot { it.id == memory.id }) }
}
