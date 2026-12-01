package ch.rolfwalker.nutrisight.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

/** New id in the iOS form (upper-case UUID string), so backups can be exchanged with the iPhone. */
fun newId(): String = UUID.randomUUID().toString().uppercase()

/** Fixed id of the first (only) person (PersonID.primary on iOS). */
const val PRIMARY_PERSON = "00000000-0000-0000-0000-000000000001"

@Serializable
enum class MealType(val label: String) {
    @SerialName("breakfast") breakfast("Frühstück"),
    @SerialName("lunch") lunch("Mittagessen"),
    @SerialName("dinner") dinner("Abendessen"),
    @SerialName("snack") snack("Snack");

    companion object {
        /** Suggestion from the time of day (MealType.suggested). */
        fun suggested(hour: Int = java.time.LocalTime.now().hour): MealType = when (hour) {
            in 4..9 -> breakfast
            in 10..14 -> lunch
            in 17..21 -> dinner
            else -> snack
        }

        fun ofAI(value: String?): MealType = when (value?.uppercase()) {
            "BREAKFAST" -> breakfast
            "LUNCH" -> lunch
            "DINNER" -> dinner
            else -> snack
        }

        fun of(raw: String?): MealType = entries.firstOrNull { it.name == raw } ?: snack
    }
}

@Serializable
enum class MealSource(val label: String) {
    @SerialName("photo") photo("Foto"),
    @SerialName("text") text("Beschreibung"),
    @SerialName("barcode") barcode("Barcode"),
    @SerialName("search") search("Suche"),
    @SerialName("manual") manual("Manuell"),
    @SerialName("favorite") favorite("Favorit");

    companion object {
        fun of(raw: String?): MealSource = entries.firstOrNull { it.name == raw } ?: manual
    }
}

/** One ingredient of a meal (MealItem). Nutrients per 100 g. */
@Serializable
data class MealItem(
    val id: String = newId(),
    val name: String = "",
    val grams: Double = 100.0,
    val per100g: Nutrients = Nutrients.zero,
    val sortIndex: Int = 0,
) {
    val nutrients: Nutrients get() = per100g.scaled(grams)
}

/** A meal (SchemaV5.Meal). [date] in epoch ms. The photo lives in files/MealPhotos/<id>.jpg ([hasPhoto]). */
@Serializable
data class Meal(
    val id: String = newId(),
    val name: String = "",
    val date: Long = System.currentTimeMillis(),
    val mealType: MealType = MealType.snack,
    val source: MealSource = MealSource.manual,
    val note: String = "",
    val isFavorite: Boolean = false,
    val personID: String = PRIMARY_PERSON,
    val confidence: Double? = null,
    val aiNotes: String = "",
    val hasPhoto: Boolean = false,
    val items: List<MealItem> = emptyList(),
) {
    val sortedItems: List<MealItem> get() = items.sortedBy { it.sortIndex }
    val totals: Nutrients get() = items.sumNutrients { it.nutrients }
    val totalGrams: Double get() = items.sumOf { it.grams }
    val day: LocalDate get() = Days.of(date)
}

@Serializable
data class WeightEntry(
    val id: String = newId(),
    val date: Long = System.currentTimeMillis(),
    val kg: Double = 0.0,
    val fromHealth: Boolean = false,
    val personID: String = PRIMARY_PERSON,
)

@Serializable
data class WaterEntry(
    val id: String = newId(),
    val date: Long = System.currentTimeMillis(),
    val ml: Double = 0.0,
    val personID: String = PRIMARY_PERSON,
)

/** Learned about a food: typical amount and confirmed nutrients (FoodMemory). */
@Serializable
data class FoodMemory(
    val id: String = newId(),
    val key: String = "",
    val name: String = "",
    val typicalGrams: Double = 100.0,
    val per100g: Nutrients = Nutrients.zero,
    val hasVerifiedNutrients: Boolean = false,
    val useCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
)

/** One AI request with tokens and estimated cost (UsageRecord). */
@Serializable
data class UsageRecord(
    val id: String = newId(),
    val date: Long = System.currentTimeMillis(),
    val model: String = "",
    val kind: String = "photo",
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val costUSD: Double = 0.0,
    val personID: String = PRIMARY_PERSON,
)

/** A completed fasting phase (FastingRecord). */
@Serializable
data class FastingRecord(
    val id: String = newId(),
    val personID: String = PRIMARY_PERSON,
    val start: Long = 0,
    val end: Long = 0,
    val goalHours: Int = 16,
)

/** Everything the app stores (the SwiftData container). */
@Serializable
data class AppData(
    val meals: List<Meal> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val water: List<WaterEntry> = emptyList(),
    val memory: List<FoodMemory> = emptyList(),
    val usage: List<UsageRecord> = emptyList(),
    val fasting: List<FastingRecord> = emptyList(),
)
