package ch.rolfwalker.nutrisight.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/** The 33 nutrients (NutrientKind in Nutrients.swift). Order = iOS order (also the order of the BLV "k" arrays). */
enum class NutrientKind(val label: String, val unit: String, val digits: Int = 0) {
    calories("Kalorien", "kcal"),
    protein("Protein", "g"),
    carbs("Kohlenhydrate", "g"),
    fat("Fett", "g"),
    fiber("Ballaststoffe", "g"),
    sugar("Zucker", "g"),
    saturatedFat("Gesättigte Fette", "g"),
    sodium("Natrium", "mg"),
    potassium("Kalium", "mg"),
    vitaminA("Vitamin A", "µg"),
    vitaminC("Vitamin C", "mg"),
    vitaminD("Vitamin D", "µg", 1),
    calcium("Calcium", "mg"),
    iron("Eisen", "mg", 1),
    magnesium("Magnesium", "mg"),
    phosphorus("Phosphor", "mg"),
    zinc("Zink", "mg", 1),
    selenium("Selen", "µg"),
    iodine("Jod", "µg"),
    copper("Kupfer", "mg", 1),
    manganese("Mangan", "mg", 1),
    vitaminB1("Vitamin B1", "mg", 1),
    vitaminB2("Vitamin B2", "mg", 1),
    niacin("Niacin", "mg", 1),
    vitaminB6("Vitamin B6", "mg", 1),
    vitaminB12("Vitamin B12", "µg", 1),
    folate("Folat", "µg"),
    vitaminE("Vitamin E", "mg", 1),
    vitaminK("Vitamin K", "µg"),
    caffeine("Koffein", "mg"),
    cholesterol("Cholesterin", "mg"),
    monounsaturatedFat("Einfach unges. Fette", "g", 1),
    polyunsaturatedFat("Mehrfach unges. Fette", "g", 1);

    val isMacro: Boolean get() = this == calories || this == protein || this == carbs || this == fat

    /** Less is better (upper limit instead of goal). */
    val isLimit: Boolean get() = this == sugar || this == saturatedFat || this == sodium

    companion object {
        val macros = listOf(protein, carbs, fat)
        val detail = listOf(fiber, sugar, saturatedFat, sodium)
        val micros = listOf(potassium, vitaminA, vitaminC, vitaminD, calcium, iron)
        val extended = listOf(magnesium, phosphorus, zinc, selenium, iodine, copper, manganese, vitaminB1, vitaminB2, niacin,
            vitaminB6, vitaminB12, folate, vitaminE, vitaminK, caffeine, cholesterol, monounsaturatedFat, polyunsaturatedFat)
        fun of(raw: String): NutrientKind? = entries.firstOrNull { it.name == raw }
    }
}

/**
 * Nutrient values (absolute for a portion/day, or per 100 g, or as daily goals). Immutable; use [with] or [edit].
 * JSON form = iOS form: an object with one number per nutrient name, missing fields count as 0.
 */
@Serializable(with = NutrientsSerializer::class)
class Nutrients(values: DoubleArray? = null) {
    private val v: DoubleArray = values?.copyOf(SIZE) ?: DoubleArray(SIZE)

    operator fun get(kind: NutrientKind): Double = v[kind.ordinal]
    fun with(kind: NutrientKind, value: Double): Nutrients = Nutrients(v).also { it.v[kind.ordinal] = value }
    fun edit(block: (DoubleArray) -> Unit): Nutrients = Nutrients(v).also { block(it.v) }
    fun toArray(): DoubleArray = v.copyOf()

    val calories get() = v[0]
    val protein get() = v[1]
    val carbs get() = v[2]
    val fat get() = v[3]
    val fiber get() = v[4]
    val sugar get() = v[5]
    val saturatedFat get() = v[6]
    val sodium get() = v[7]
    val potassium get() = v[8]
    val vitaminA get() = v[9]
    val vitaminC get() = v[10]
    val vitaminD get() = v[11]
    val calcium get() = v[12]
    val iron get() = v[13]

    /** Per-100 g values scaled to [grams]. */
    fun scaled(grams: Double): Nutrients = this * (maxOf(grams, 0.0) / 100.0)

    operator fun times(f: Double): Nutrients = Nutrients(DoubleArray(SIZE) { v[it] * f })
    operator fun plus(o: Nutrients): Nutrients = Nutrients(DoubleArray(SIZE) { v[it] + o.v[it] })

    /** kcal from macros (4/4/9) when calories are missing. */
    val caloriesFromMacros: Double get() = protein * 4 + carbs * 4 + fat * 9

    val isZero: Boolean get() = v.all { it == 0.0 }

    override fun equals(other: Any?) = other is Nutrients && other.v.contentEquals(v)
    override fun hashCode() = v.contentHashCode()
    override fun toString() = NutrientKind.entries.filter { v[it.ordinal] != 0.0 }.joinToString(prefix = "Nutrients(", postfix = ")") { "${it.name}=${v[it.ordinal]}" }

    companion object {
        val SIZE = NutrientKind.entries.size
        val zero = Nutrients()

        fun of(
            calories: Double = 0.0, protein: Double = 0.0, carbs: Double = 0.0, fat: Double = 0.0, fiber: Double = 0.0,
            sugar: Double = 0.0, saturatedFat: Double = 0.0, sodium: Double = 0.0, potassium: Double = 0.0,
            vitaminA: Double = 0.0, vitaminC: Double = 0.0, vitaminD: Double = 0.0, calcium: Double = 0.0, iron: Double = 0.0,
        ) = Nutrients(doubleArrayOf(calories, protein, carbs, fat, fiber, sugar, saturatedFat, sodium, potassium, vitaminA, vitaminC, vitaminD, calcium, iron))

        fun of(map: Map<NutrientKind, Double>) = Nutrients().edit { a -> map.forEach { (k, x) -> a[k.ordinal] = x } }

        /** Default goals (SettingsData.goals on iOS). */
        val defaultGoals = of(
            calories = 2000.0, protein = 150.0, carbs = 200.0, fat = 65.0, fiber = 30.0, sugar = 50.0, saturatedFat = 20.0,
            sodium = 2300.0, potassium = 3400.0, vitaminA = 900.0, vitaminC = 90.0, vitaminD = 20.0, calcium = 1000.0, iron = 8.0,
        )

        fun sum(list: Iterable<Nutrients>): Nutrients = list.fold(zero) { a, b -> a + b }
    }
}

object NutrientsSerializer : KSerializer<Nutrients> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun serialize(encoder: Encoder, value: Nutrients) {
        val obj = JsonObject(NutrientKind.entries.associate { it.name to JsonPrimitive(value[it]) })
        (encoder as JsonEncoder).encodeJsonElement(obj)
    }

    override fun deserialize(decoder: Decoder): Nutrients {
        val obj = (decoder as JsonDecoder).decodeJsonElement() as? JsonObject ?: return Nutrients()
        return Nutrients().edit { a ->
            for (k in NutrientKind.entries) a[k.ordinal] = (obj[k.name] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        }
    }
}

/** Sum of all values of a list. */
fun <T> Iterable<T>.sumNutrients(selector: (T) -> Nutrients): Nutrients = fold(Nutrients.zero) { a, x -> a + selector(x) }

@Suppress("unused")
private fun JsonPrimitive.d() = jsonPrimitive.doubleOrNull ?: 0.0
