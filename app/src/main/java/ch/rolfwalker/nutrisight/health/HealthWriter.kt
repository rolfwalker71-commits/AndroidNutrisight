package ch.rolfwalker.nutrisight.health

import android.content.Context
import android.content.SharedPreferences
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Volume
import ch.rolfwalker.nutrisight.core.AppData
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.WaterEntry
import ch.rolfwalker.nutrisight.core.WeightEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

/**
 * Writes meals (all nutrients Health Connect knows), water and weights to Health Connect (HealthKitManager.write…/delete…).
 * Runs as a SyncCoordinator hook after every data change: new or changed entries are written (upsert by
 * clientRecordId = our id), removed ones deleted. What was written is tracked in private preferences.
 */
internal object HealthWriter {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private const val INITIALIZED = "initialized"
    /** On the very first run only the last days are written, older entries are taken as known (iOS writes only new entries). */
    private const val FIRST_RUN_DAYS = 7L

    private fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("health_written", Context.MODE_PRIVATE)

    /** Hook (main thread): takes a snapshot and syncs in the background. */
    fun hook(context: Context) {
        if (!Settings.data.healthWriteEnabled) return
        if (!HealthConnect.isAvailable(context)) return
        val data = Store.data
        scope.launch { lock.withLock { runCatching { sync(context, data) } } }
    }

    /**
     * Takes all current entries as already written, without writing (after a restore: like iOS, restored data is not
     * sent to Health). Call on the main thread right after the Store change.
     */
    fun markAllWritten(context: Context, data: AppData = Store.data) {
        val edit = prefs(context).edit()
        prefs(context).all.keys.filter { it != INITIALIZED }.forEach { edit.remove(it) }
        data.meals.forEach { edit.putString("meal:${it.id}", mealHash(it)) }
        data.water.forEach { edit.putString("water:${it.id}", waterHash(it)) }
        data.weights.forEach { edit.putString("weight:${it.id}", weightHash(it)) }
        edit.putBoolean(INITIALIZED, true).apply()
    }

    /** Forgets what was written, so deleting everything in the app leaves Health Connect untouched («Alle Daten löschen»). */
    fun forgetAll(context: Context) {
        val edit = prefs(context).edit()
        prefs(context).all.keys.filter { it != INITIALIZED }.forEach { edit.remove(it) }
        edit.apply()
    }

    private fun mealHash(m: Meal) = listOf(m.date, m.name, m.mealType, m.totals).hashCode().toString()
    private fun waterHash(w: WaterEntry) = listOf(w.date, w.ml).hashCode().toString()
    private fun weightHash(w: WeightEntry) = listOf(w.date, w.kg).hashCode().toString()

    private suspend fun sync(context: Context, data: AppData) {
        val client = HealthConnect.client(context) ?: return
        val granted = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        val prefs = prefs(context)
        val firstRun = !prefs.getBoolean(INITIALIZED, false)
        val cutoff = System.currentTimeMillis() - FIRST_RUN_DAYS * 86_400_000L
        val version = System.currentTimeMillis()

        if (HealthPermission.getWritePermission(NutritionRecord::class) in granted)
            syncType(client, prefs, "meal", NutritionRecord::class, data.meals, { it.id }, { it.date }, ::mealHash, firstRun, cutoff) { mealRecord(it, version) }
        if (HealthPermission.getWritePermission(HydrationRecord::class) in granted)
            syncType(client, prefs, "water", HydrationRecord::class, data.water.filter { it.ml > 0 && it.ml < 100_000 }, { it.id }, { it.date }, ::waterHash, firstRun, cutoff) { waterRecord(it, version) }
        if (HealthPermission.getWritePermission(WeightRecord::class) in granted)
            syncType(client, prefs, "weight", WeightRecord::class, data.weights.filter { !it.fromHealth && it.kg in 1.0..999.0 }, { it.id }, { it.date }, ::weightHash, firstRun, cutoff) { weightRecord(it, version) }

        if (firstRun) prefs.edit().putBoolean(INITIALIZED, true).apply()
    }

    private suspend fun <T> syncType(
        client: HealthConnectClient, prefs: SharedPreferences, prefix: String, type: KClass<out Record>, items: List<T>,
        id: (T) -> String, date: (T) -> Long, hash: (T) -> String, firstRun: Boolean, cutoff: Long, record: (T) -> Record,
    ) {
        val known = prefs.all.filterKeys { it.startsWith("$prefix:") }.mapKeys { it.key.removePrefix("$prefix:") }
        val edit = prefs.edit()
        val toWrite = mutableListOf<T>()
        for (item in items) {
            val h = hash(item)
            if (known[id(item)] == h) continue
            if (firstRun && date(item) < cutoff) { edit.putString("$prefix:${id(item)}", h); continue }
            toWrite += item
        }
        toWrite.chunked(100).forEach { chunk ->
            if (runCatching { client.insertRecords(chunk.map(record)) }.isSuccess)
                chunk.forEach { edit.putString("$prefix:${id(it)}", hash(it)) }
        }
        val current = items.map(id).toHashSet()
        val removed = known.keys.filter { it !in current }
        removed.chunked(100).forEach { chunk ->
            if (runCatching { client.deleteRecords(type, emptyList(), chunk) }.isSuccess) chunk.forEach { edit.remove("$prefix:$it") }
        }
        edit.apply()
    }

    private fun offset(ms: Long): ZoneOffset = ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(ms))

    private fun mealRecord(m: Meal, version: Long): Record {
        val t = m.totals
        fun g(k: NutrientKind) = t[k].takeIf { it > 0 }?.let { Mass.grams(it) }
        fun mg(k: NutrientKind) = t[k].takeIf { it > 0 }?.let { Mass.milligrams(it) }
        fun ug(k: NutrientKind) = t[k].takeIf { it > 0 }?.let { Mass.micrograms(it) }
        val start = Instant.ofEpochMilli(m.date)
        val end = start.plusSeconds(60)
        return NutritionRecord(
            startTime = start, startZoneOffset = offset(m.date), endTime = end, endZoneOffset = offset(m.date),
            metadata = Metadata.manualEntry(clientRecordId = m.id, clientRecordVersion = version),
            energy = t.calories.takeIf { it > 0 }?.let { Energy.kilocalories(it) },
            protein = g(NutrientKind.protein),
            totalCarbohydrate = g(NutrientKind.carbs),
            totalFat = g(NutrientKind.fat),
            dietaryFiber = g(NutrientKind.fiber),
            sugar = g(NutrientKind.sugar),
            saturatedFat = g(NutrientKind.saturatedFat),
            sodium = mg(NutrientKind.sodium),
            potassium = mg(NutrientKind.potassium),
            vitaminA = ug(NutrientKind.vitaminA),
            vitaminC = mg(NutrientKind.vitaminC),
            vitaminD = ug(NutrientKind.vitaminD),
            calcium = mg(NutrientKind.calcium),
            iron = mg(NutrientKind.iron),
            magnesium = mg(NutrientKind.magnesium),
            phosphorus = mg(NutrientKind.phosphorus),
            zinc = mg(NutrientKind.zinc),
            selenium = ug(NutrientKind.selenium),
            iodine = ug(NutrientKind.iodine),
            copper = mg(NutrientKind.copper),
            manganese = mg(NutrientKind.manganese),
            thiamin = mg(NutrientKind.vitaminB1),
            riboflavin = mg(NutrientKind.vitaminB2),
            niacin = mg(NutrientKind.niacin),
            vitaminB6 = mg(NutrientKind.vitaminB6),
            vitaminB12 = ug(NutrientKind.vitaminB12),
            folate = ug(NutrientKind.folate),
            vitaminE = mg(NutrientKind.vitaminE),
            vitaminK = ug(NutrientKind.vitaminK),
            caffeine = mg(NutrientKind.caffeine),
            cholesterol = mg(NutrientKind.cholesterol),
            monounsaturatedFat = g(NutrientKind.monounsaturatedFat),
            polyunsaturatedFat = g(NutrientKind.polyunsaturatedFat),
            name = m.name.takeIf { it.isNotBlank() },
            mealType = when (m.mealType) {
                MealType.breakfast -> androidx.health.connect.client.records.MealType.MEAL_TYPE_BREAKFAST
                MealType.lunch -> androidx.health.connect.client.records.MealType.MEAL_TYPE_LUNCH
                MealType.dinner -> androidx.health.connect.client.records.MealType.MEAL_TYPE_DINNER
                MealType.snack -> androidx.health.connect.client.records.MealType.MEAL_TYPE_SNACK
            },
        )
    }

    private fun waterRecord(w: WaterEntry, version: Long): Record {
        val start = Instant.ofEpochMilli(w.date)
        return HydrationRecord(start, offset(w.date), start.plusSeconds(60), offset(w.date), Volume.milliliters(w.ml),
            Metadata.manualEntry(clientRecordId = w.id, clientRecordVersion = version))
    }

    private fun weightRecord(w: WeightEntry, version: Long): Record =
        WeightRecord(Instant.ofEpochMilli(w.date), offset(w.date), Mass.kilograms(w.kg), Metadata.manualEntry(clientRecordId = w.id, clientRecordVersion = version))
}
