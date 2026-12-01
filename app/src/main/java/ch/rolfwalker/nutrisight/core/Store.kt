package ch.rolfwalker.nutrisight.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false; coerceInputValues = true }

/**
 * The app's data (replaces the SwiftData container). Held in Compose state so every screen updates, persisted as
 * `files/data.json`. Widgets, receivers and workers run in the same process and read the same object.
 *
 * Every change calls [onChange] (debounced ~600 ms), which runs SyncCoordinator (widgets, notifications, Health
 * Connect, backup). All mutations must happen on the main thread.
 */
object Store {
    private lateinit var file: File
    private lateinit var photoDir: File
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    var data by mutableStateOf(AppData())
        private set

    var onChange: (() -> Unit)? = null
    private val fire = Runnable { onChange?.invoke() }

    fun init(context: Context) {
        if (::file.isInitialized) return
        file = File(context.filesDir, "data.json")
        photoDir = File(context.filesDir, "MealPhotos").apply { mkdirs() }
        data = read() ?: AppData()
    }

    private fun read(): AppData? = runCatching { AppJson.decodeFromString(AppData.serializer(), file.readText()) }.getOrNull()

    fun reload() { read()?.let { data = it } }

    private fun persist(new: AppData, notify: Boolean = true) {
        data = new
        val text = AppJson.encodeToString(AppData.serializer(), new)
        io.execute {
            val tmp = File(file.parentFile, "data.json.tmp")
            tmp.writeText(text)
            tmp.renameTo(file)
        }
        if (notify) changed()
    }

    fun edit(notify: Boolean = true, block: (AppData) -> AppData) = persist(block(data), notify)

    /** Schedules the side effects (debounced). */
    fun changed() {
        main.removeCallbacks(fire)
        main.postDelayed(fire, 600)
    }

    // ---- Queries --------------------------------------------------------------------------------------------------

    fun meal(id: String): Meal? = data.meals.firstOrNull { it.id == id }
    fun meals(day: LocalDate): List<Meal> = data.meals.filter { it.day == day }.sortedBy { it.date }
    fun meals(from: LocalDate, toExclusive: LocalDate): List<Meal> =
        data.meals.filter { !it.day.isBefore(from) && it.day.isBefore(toExclusive) }.sortedBy { it.date }
    fun totals(day: LocalDate): Nutrients = meals(day).sumNutrients { it.totals }
    fun water(day: LocalDate): List<WaterEntry> = data.water.filter { Days.of(it.date) == day }.sortedBy { it.date }
    fun waterMl(day: LocalDate): Double = water(day).sumOf { it.ml }
    val favorites: List<Meal> get() = data.meals.filter { it.isFavorite }.sortedByDescending { it.date }
    /** Weights sorted by date (oldest first). */
    val weights: List<WeightEntry> get() = data.weights.sortedBy { it.date }
    val latestWeight: WeightEntry? get() = data.weights.maxByOrNull { it.date }
    val fastingRecords: List<FastingRecord> get() = data.fasting.sortedByDescending { it.end }

    /** Days in a row (ending today or yesterday) with at least one meal. */
    fun streak(today: LocalDate = LocalDate.now()): Int {
        val days = data.meals.map { it.day }.toHashSet()
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) { n++; d = d.minusDays(1) }
        return n
    }

    // ---- Meals ----------------------------------------------------------------------------------------------------

    /** Insert or replace a meal (by id). Optional new photo (JPEG bytes) is written to files/MealPhotos. */
    fun upsertMeal(meal: Meal, photo: ByteArray? = null) {
        var m = meal
        if (photo != null) {
            writePhoto(meal.id, photo)
            m = m.copy(hasPhoto = true)
        }
        edit { d ->
            val list = d.meals.filterNot { it.id == m.id } + m
            d.copy(meals = list)
        }
    }

    fun deleteMeal(id: String) {
        photoFile(id).delete()
        photoCache.remove(id)
        edit { it.copy(meals = it.meals.filterNot { m -> m.id == id }) }
    }

    fun setFavorite(id: String, favorite: Boolean) =
        edit { d -> d.copy(meals = d.meals.map { if (it.id == id) it.copy(isFavorite = favorite) else it }) }

    // ---- Water, weight --------------------------------------------------------------------------------------------

    fun addWater(ml: Double, date: Long = System.currentTimeMillis()): WaterEntry {
        val e = WaterEntry(date = date, ml = ml)
        edit { it.copy(water = it.water + e) }
        return e
    }

    fun deleteWater(id: String) = edit { it.copy(water = it.water.filterNot { w -> w.id == id }) }

    fun addWeight(kg: Double, date: Long = System.currentTimeMillis(), fromHealth: Boolean = false): WeightEntry {
        val e = WeightEntry(date = date, kg = kg, fromHealth = fromHealth)
        edit { it.copy(weights = it.weights + e) }
        return e
    }

    fun deleteWeight(id: String) = edit { it.copy(weights = it.weights.filterNot { w -> w.id == id }) }

    // ---- Memory, usage, fasting -----------------------------------------------------------------------------------

    fun upsertMemory(m: FoodMemory) = edit(notify = false) { d -> d.copy(memory = d.memory.filterNot { it.key == m.key } + m) }
    fun memory(key: String): FoodMemory? = data.memory.firstOrNull { it.key == key }
    fun clearMemory() = edit(notify = false) { it.copy(memory = emptyList()) }

    fun addUsage(r: UsageRecord) = edit(notify = false) { it.copy(usage = it.usage + r) }

    fun addFastingRecord(r: FastingRecord) = edit { it.copy(fasting = it.fasting + r) }
    fun deleteFastingRecord(id: String) = edit { it.copy(fasting = it.fasting.filterNot { f -> f.id == id }) }

    /** Replace all data (restore). */
    fun replaceAll(new: AppData) = persist(new)

    // ---- Photos ---------------------------------------------------------------------------------------------------

    private val photoCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun photoFile(mealId: String) = File(photoDir, "$mealId.jpg")
    fun photoBytes(mealId: String): ByteArray? = photoFile(mealId).takeIf { it.exists() }?.readBytes()

    fun writePhoto(mealId: String, jpeg: ByteArray) {
        photoFile(mealId).writeBytes(jpeg)
        photoCache.remove(mealId)
    }

    fun photo(mealId: String): Bitmap? {
        photoCache.get(mealId)?.let { return it }
        val f = photoFile(mealId)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.path)?.also { photoCache.put(mealId, it) }
    }
}
