package ch.rolfwalker.nutrisight.data

import ch.rolfwalker.nutrisight.NutriSightApp
import ch.rolfwalker.nutrisight.core.AppJson
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer
import kotlin.math.max

/** Normalisation and similarity of food names (FoodKey in MemoryService.swift). */
object FoodKey {
    fun make(name: String): String {
        var text = Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
        // ignore bracket additions ("Haferflocken (Bio)")
        while (true) {
            val open = text.indexOf('(')
            if (open < 0) break
            val close = text.indexOf(')', open)
            if (close < 0) break
            text = text.removeRange(open, close + 1)
        }
        val letters = text.map { if (it.isLetter() || it == ' ') it else ' ' }.joinToString("")
        return letters.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun tokens(key: String): Set<String> = key.split(' ').filter { it.isNotEmpty() }.toSet()

    /** Equal, or for several words very similar (Jaccard ≥ 0.75). Single words must match exactly. */
    fun matches(a: String, b: String): Boolean {
        if (a == b) return true
        val ta = tokens(a)
        val tb = tokens(b)
        if (ta.size <= 1 || tb.size <= 1) return false
        val inter = ta.intersect(tb).size.toDouble()
        val union = ta.union(tb).size.toDouble()
        return union > 0 && inter / union >= 0.75
    }
}

/** A food search hit (FoodHit in OpenFoodFacts.swift). */
data class FoodHit(
    val id: String,
    val name: String,
    val brand: String? = null,
    val barcode: String? = null,
    val imageURL: String? = null,
    val servingGrams: Double? = null,
    val servingLabel: String? = null,
    val per100g: Nutrients,
    val source: Source = Source.openFoodFacts,
) {
    enum class Source { openFoodFacts, swiss }
}

/** Entry of the Swiss food composition database (BLV), values per 100 g edible portion. */
data class SwissFood(
    val id: Int,
    val name: String,
    val synonyms: List<String>,
    val category: String,
    val per100g: Nutrients,
) {
    internal val nameKey = FoodKey.make(name)
    internal val synonymKeys = synonyms.map(FoodKey::make)
    /** Name before the first comma ("Banane") and the rest ("roh"). */
    internal val baseKey = FoodKey.make(name.split(",", limit = 2).first())
    internal val qualifierKey = FoodKey.make(name.split(",", limit = 2).getOrElse(1) { "" })

    override fun equals(other: Any?) = other is SwissFood && other.id == id
    override fun hashCode() = id
}

/**
 * Offline access to the embedded Swiss food composition database (assets/blv-foods.json).
 * Source: BLV – Bundesamt für Lebensmittelsicherheit und Veterinärwesen, opendata.swiss (attribution required).
 */
object SwissFoodDB {
    const val attribution = "Schweizer Nährwertdatenbank, Bundesamt für Lebensmittelsicherheit und Veterinärwesen (BLV), naehrwertdaten.ch"

    val all: List<SwissFood> by lazy { load() }

    private fun load(): List<SwissFood> = runCatching {
        val text = NutriSightApp.context.assets.open("blv-foods.json").bufferedReader().use { it.readText() }
        val root = AppJson.parseToJsonElement(text).jsonObject
        root["foods"]!!.jsonArray.mapNotNull { el ->
            val d = el as? JsonObject ?: return@mapNotNull null
            val id = d["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val name = d["n"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val values = (d["k"] as? JsonArray)?.map { it.jsonPrimitive.doubleOrNull ?: 0.0 } ?: return@mapNotNull null
            if (values.size < 14) return@mapNotNull null
            val n = Nutrients().edit { a -> values.take(NutrientKind.entries.size).forEachIndexed { i, x -> a[i] = x } }
            val syn = (d["s"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            SwissFood(id, name, syn, d["c"]?.jsonPrimitive?.contentOrNull ?: "", n)
        }
    }.getOrDefault(emptyList())

    /** Search while typing: every query word must start a word in the name (or a synonym). */
    fun search(query: String, limit: Int = 15, foods: List<SwissFood> = all): List<SwissFood> {
        val queryKey = FoodKey.make(query)
        if (FoodKey.tokens(queryKey).isEmpty()) return emptyList()
        val queryWords = queryKey.split(' ').filter { it.isNotEmpty() }
        val scored = ArrayList<Pair<SwissFood, Double>>()
        for (food in foods) {
            var best = -1.0
            for (key in listOf(food.nameKey) + food.synonymKeys) best = max(best, score(queryKey, queryWords, key))
            if (best >= 0) scored += food to best
        }
        return scored.sortedWith { a, b -> if (a.second != b.second) b.second.compareTo(a.second) else a.first.name.length.compareTo(b.first.name.length) }
            .take(limit).map { it.first }
    }

    private fun score(queryKey: String, queryWords: List<String>, haystackKey: String): Double {
        if (haystackKey == queryKey) return 1000.0
        val words = haystackKey.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return -1.0
        for (q in queryWords) if (words.none { it.startsWith(q) }) return -1.0
        var score = 500.0
        score -= max(0, words.size - queryWords.size) * 25.0
        if (words.first().startsWith(queryWords[0])) score += 60
        score -= haystackKey.length * 0.2
        return score
    }

    /** Suggestions for an AI ingredient name (e.g. "Poulet"). */
    fun suggestions(name: String, limit: Int = 5) = search(name, limit)

    /**
     * Only when the hit is unambiguous enough to take values automatically: 1. same name or synonym, 2. otherwise the
     * same base name ("Banane" → "Banane, roh") when there is exactly one entry or exactly one "roh".
     */
    fun exactMatch(name: String, foods: List<SwissFood> = all): SwissFood? {
        val key = FoodKey.make(name)
        if (key.isEmpty()) return null
        foods.firstOrNull { it.nameKey == key || key in it.synonymKeys }?.let { return it }
        val sameBase = foods.filter { it.baseKey == key }
        if (sameBase.size == 1) return sameBase[0]
        val raw = sameBase.filter { "roh" in it.qualifierKey.split(' ') }
        return if (raw.size == 1) raw[0] else null
    }

    fun hit(food: SwissFood) = FoodHit(id = "blv-${food.id}", name = food.name, per100g = food.per100g, source = FoodHit.Source.swiss)
}
