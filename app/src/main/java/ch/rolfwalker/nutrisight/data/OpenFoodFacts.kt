package ch.rolfwalker.nutrisight.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import ch.rolfwalker.nutrisight.core.AppJson
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Product search and barcode lookup in Open Food Facts (OpenFoodFacts.swift). Data: Open Food Facts, ODbL. */
object OpenFoodFacts {
    const val attribution = "Produktdaten: Open Food Facts (openfoodfacts.org), ODbL"
    private const val USER_AGENT = "NutriSight-Android/1.0 (private hobby project)"
    private const val FIELDS = "code,product_name,product_name_de,brands,image_front_small_url,serving_size,serving_quantity,nutriments"

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build()
    }

    suspend fun search(query: String, limit: Int = 20): List<FoodHit> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        for (domain in listOf("ch.openfoodfacts.org", "world.openfoodfacts.org")) {
            val url = "https://$domain/cgi/search.pl".toHttpUrl().newBuilder()
                .addQueryParameter("search_terms", q)
                .addQueryParameter("search_simple", "1")
                .addQueryParameter("action", "process")
                .addQueryParameter("json", "1")
                .addQueryParameter("page_size", limit.toString())
                .addQueryParameter("lc", "de")
                .addQueryParameter("fields", FIELDS)
                .build()
            val products = runCatching { (fetchJson(url.toString())?.get("products") as? JsonArray) }.getOrNull() ?: continue
            val hits = products.mapNotNull { (it as? JsonObject)?.let(::hit) }
            if (hits.isNotEmpty()) return@withContext hits
        }
        emptyList()
    }

    suspend fun product(barcode: String): FoodHit? = withContext(Dispatchers.IO) {
        val code = barcode.filter { it.isDigit() }
        if (code.isEmpty()) return@withContext null
        val root = runCatching { fetchJson("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=$FIELDS") }.getOrNull()
        (root?.get("product") as? JsonObject)?.let(::hit)
    }

    // ---- Images (product thumbnails in the search) ---------------------------------------------------------------

    private val imageCache = LruCache<String, Bitmap>(60)

    suspend fun image(url: String): Bitmap? {
        imageCache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use { r ->
                    if (!r.isSuccessful) null else BitmapFactory.decodeStream(r.body.byteStream())
                }
            }.getOrNull()?.also { imageCache.put(url, it) }
        }
    }

    // ---- Internal ------------------------------------------------------------------------------------------------

    private fun fetchJson(url: String): JsonObject? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return http.newCall(request).execute().use { r ->
            if (r.code != 200) null else AppJson.parseToJsonElement(r.body.string()).jsonObject
        }
    }

    private fun str(e: JsonElement?): String? = (e as? JsonPrimitive)?.contentOrNull

    private fun hit(product: JsonObject): FoodHit? {
        val nutriments = product["nutriments"] as? JsonObject ?: JsonObject(emptyMap())
        val per100 = nutrients(nutriments)
        if (!(per100.calories > 0 || per100.protein > 0 || per100.carbs > 0 || per100.fat > 0)) return null

        val name = listOf(str(product["product_name_de"]), str(product["product_name"]))
            .mapNotNull { it?.trim() }.firstOrNull { it.isNotEmpty() } ?: "Unbenanntes Produkt"
        val brand = str(product["brands"])?.split(",")?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val code = str(product["code"])
        val serving = number(product["serving_quantity"])
        return FoodHit(
            id = code ?: UUID.randomUUID().toString(),
            name = name.replace("ß", "ss"),
            brand = brand,
            barcode = code,
            imageURL = str(product["image_front_small_url"]),
            servingGrams = if ((serving ?: 0.0) > 0) serving else null,
            servingLabel = str(product["serving_size"]),
            per100g = per100,
        )
    }

    private fun nutrients(n: JsonObject): Nutrients {
        fun num(key: String) = number(n[key])
        val salt = num("salt_100g") ?: 0.0
        var sodium = num("sodium_100g") ?: 0.0
        if (sodium > 0) { if (sodium < 1) sodium *= 1000 } else sodium = salt * 400
        // OFF delivers minerals in g/100 g
        fun mg(key: String): Double { val v = num(key) ?: 0.0; return if (v < 1) v * 1000 else v }
        fun micro(key: String, unitFactor: Double) = (num(key) ?: 0.0) * unitFactor

        val m = mutableMapOf<NutrientKind, Double>()
        m[NutrientKind.calories] = num("energy-kcal_100g") ?: num("energy-kcal") ?: 0.0
        m[NutrientKind.protein] = num("proteins_100g") ?: 0.0
        m[NutrientKind.carbs] = num("carbohydrates_100g") ?: 0.0
        m[NutrientKind.fat] = num("fat_100g") ?: 0.0
        m[NutrientKind.fiber] = num("fiber_100g") ?: 0.0
        m[NutrientKind.sugar] = num("sugars_100g") ?: 0.0
        m[NutrientKind.saturatedFat] = num("saturated-fat_100g") ?: 0.0
        m[NutrientKind.sodium] = sodium
        m[NutrientKind.potassium] = if ((num("potassium_100g") ?: 0.0) > 0) mg("potassium_100g") else 0.0
        m[NutrientKind.calcium] = if ((num("calcium_100g") ?: 0.0) > 0) mg("calcium_100g") else 0.0
        m[NutrientKind.iron] = micro("iron_100g", 1000.0)
        m[NutrientKind.vitaminA] = micro("vitamin-a_100g", 1_000_000.0)
        m[NutrientKind.vitaminC] = micro("vitamin-c_100g", 1000.0)
        m[NutrientKind.vitaminD] = micro("vitamin-d_100g", 1_000_000.0)
        m[NutrientKind.magnesium] = micro("magnesium_100g", 1000.0)
        m[NutrientKind.phosphorus] = micro("phosphorus_100g", 1000.0)
        m[NutrientKind.zinc] = micro("zinc_100g", 1000.0)
        m[NutrientKind.copper] = micro("copper_100g", 1000.0)
        m[NutrientKind.manganese] = micro("manganese_100g", 1000.0)
        m[NutrientKind.selenium] = micro("selenium_100g", 1_000_000.0)
        m[NutrientKind.iodine] = micro("iodine_100g", 1_000_000.0)
        m[NutrientKind.vitaminB1] = micro("vitamin-b1_100g", 1000.0)
        m[NutrientKind.vitaminB2] = micro("vitamin-b2_100g", 1000.0)
        m[NutrientKind.niacin] = micro("vitamin-pp_100g", 1000.0)
        m[NutrientKind.vitaminB6] = micro("vitamin-b6_100g", 1000.0)
        m[NutrientKind.vitaminB12] = micro("vitamin-b12_100g", 1_000_000.0)
        m[NutrientKind.folate] = micro("vitamin-b9_100g", 1_000_000.0)
        m[NutrientKind.vitaminE] = micro("vitamin-e_100g", 1000.0)
        m[NutrientKind.vitaminK] = micro("vitamin-k_100g", 1_000_000.0)
        m[NutrientKind.caffeine] = micro("caffeine_100g", 1000.0)
        m[NutrientKind.cholesterol] = micro("cholesterol_100g", 1000.0)
        m[NutrientKind.monounsaturatedFat] = num("monounsaturated-fat_100g") ?: 0.0
        m[NutrientKind.polyunsaturatedFat] = num("polyunsaturated-fat_100g") ?: 0.0
        var out = Nutrients.of(m)
        if (out.calories == 0.0) out = out.with(NutrientKind.calories, out.caloriesFromMacros)
        return out
    }

    private fun number(value: JsonElement?): Double? {
        val p = value as? JsonPrimitive ?: return null
        return if (p.isString) p.content.toDoubleOrNull() else p.doubleOrNull
    }
}
