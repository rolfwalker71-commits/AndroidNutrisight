package ch.rolfwalker.nutrisight.ai

import android.util.Base64
import ch.rolfwalker.nutrisight.core.AppJson
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.NutrientKind
import ch.rolfwalker.nutrisight.core.Nutrients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/** Direct call of the OpenAI Chat Completions API with the user's key (OpenAIClient.swift, BYOK). */
class OpenAIClient(private val apiKey: String, val model: String) {

    // ---- Public API -----------------------------------------------------------------------------------------------

    /** Analyses one or more photos (JPEG) of the same dish (e.g. from above and from the side). */
    suspend fun analyzePhotos(photos: List<ByteArray>, context: AIContext = AIContext()): AIMealResult {
        var instruction = if (photos.size > 1)
            "Analysiere diese ${photos.size} Fotos desselben Gerichts (verschiedene Blickwinkel) und gib nur JSON zurück. Nutze alle Fotos, um die Mengen genauer zu schätzen."
        else "Analysiere dieses Mahlzeitenfoto und gib nur JSON zurück."
        context.hint?.trim()?.takeIf { it.isNotEmpty() }?.let { instruction += " Hinweis des Nutzers: $it" }
        instruction += contextText(context)

        val content = buildJsonArray {
            add(buildJsonObject { put("type", "text"); put("text", instruction) })
            for (photo in photos.take(3)) {
                add(buildJsonObject {
                    put("type", "image_url")
                    putJsonObject("image_url") {
                        put("url", "data:image/jpeg;base64," + Base64.encodeToString(photo, Base64.NO_WRAP))
                        put("detail", "high")
                    }
                })
            }
        }
        val messages = buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", Prompts.photo) })
            add(buildJsonObject { put("role", "user"); put("content", content) })
        }
        return run(messages)
    }

    suspend fun estimate(description: String, context: AIContext = AIContext()): AIMealResult {
        val messages = buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", Prompts.text) })
            add(buildJsonObject {
                put("role", "user")
                put("content", "Schätze diese Mahlzeit: \"$description\". Wenn Mengen genannt sind, verwende sie." + contextText(context))
            })
        }
        return run(messages)
    }

    /** Runs the request and retries once on network, server or format errors. */
    private suspend fun run(messages: JsonArray): AIMealResult {
        var lastError: AIError = AIError.EmptyResponse()
        for (attempt in 0 until 2) {
            try {
                val (content, usage) = complete(messages)
                return parseMeal(content).copy(usage = usage)
            } catch (e: AIError) {
                lastError = e
                val retry = e is AIError.Network || e is AIError.EmptyResponse || e is AIError.BadJSON || (e is AIError.Http && e.code >= 500)
                if (!retry) throw e   // key, limit, 4xx: retrying does not help
            }
            if (attempt == 0) delay(1500)
        }
        throw lastError
    }

    // ---- Transport ------------------------------------------------------------------------------------------------

    private suspend fun complete(messages: JsonArray): Pair<String, AIUsage?> = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("model", model)
            put("messages", messages)
            putJsonObject("response_format") { put("type", "json_object") }
            // Reasoning models (gpt-5, o series) reject temperature.
            if (!Regex("^(gpt-5|o[1-9])").containsMatchIn(model)) put("temperature", 0.2)
        }
        val request = Request.Builder()
            .url("$BASE/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val (status, data) = try {
            http.newCall(request).execute().use { it.code to it.body.string() }
        } catch (e: IOException) {
            throw AIError.Network(e.localizedMessage ?: e.javaClass.simpleName)
        }
        when (status) {
            in 200..299 -> Unit
            401 -> throw AIError.InvalidKey()
            429 -> throw AIError.RateLimited()
            else -> throw AIError.Http(status, errorMessage(data) ?: "Unbekannter Fehler")
        }
        val json = runCatching { AppJson.parseToJsonElement(data).jsonObject }.getOrNull() ?: throw AIError.EmptyResponse()
        val content = ((json["choices"] as? JsonArray)?.firstOrNull() as? JsonObject)
            ?.let { it["message"] as? JsonObject }?.let { (it["content"] as? JsonPrimitive)?.contentOrNull }
        if (content.isNullOrEmpty()) throw AIError.EmptyResponse()
        val usage = (json["usage"] as? JsonObject)?.let {
            AIUsage(model, (it["prompt_tokens"] as? JsonPrimitive)?.intOrNull ?: 0, (it["completion_tokens"] as? JsonPrimitive)?.intOrNull ?: 0)
        }
        content to usage
    }

    // ---- Meal image (Android replacement of Image Playground) ----------------------------------------------------

    /** Creates a meal picture with gpt-image-1. Returns the image bytes (PNG/JPEG) and the usage. */
    suspend fun generateImage(prompt: String): Pair<ByteArray, AIUsage?> = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("model", IMAGE_MODEL)
            put("prompt", prompt)
            put("size", "1024x1024")
            put("quality", "medium")
            put("n", 1)
        }
        val request = Request.Builder()
            .url("$BASE/images/generations")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val (status, data) = try {
            imageHttp.newCall(request).execute().use { it.code to it.body.string() }
        } catch (e: IOException) {
            throw AIError.Network(e.localizedMessage ?: e.javaClass.simpleName)
        }
        when (status) {
            in 200..299 -> Unit
            401 -> throw AIError.InvalidKey()
            429 -> throw AIError.RateLimited()
            else -> throw AIError.Http(status, errorMessage(data) ?: "Unbekannter Fehler")
        }
        val json = runCatching { AppJson.parseToJsonElement(data).jsonObject }.getOrNull() ?: throw AIError.EmptyResponse()
        val b64 = ((json["data"] as? JsonArray)?.firstOrNull() as? JsonObject)?.let { (it["b64_json"] as? JsonPrimitive)?.contentOrNull }
            ?: throw AIError.EmptyResponse()
        val usage = (json["usage"] as? JsonObject)?.let {
            AIUsage(IMAGE_MODEL, (it["input_tokens"] as? JsonPrimitive)?.intOrNull ?: 0, (it["output_tokens"] as? JsonPrimitive)?.intOrNull ?: 0)
        }
        Base64.decode(b64, Base64.DEFAULT) to usage
    }

    companion object {
        private const val BASE = "https://api.openai.com/v1"
        const val IMAGE_MODEL = "gpt-image-1"
        private val JSON = "application/json".toMediaType()

        private val http: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(90, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()
        }
        private val imageHttp: OkHttpClient by lazy {
            http.newBuilder().readTimeout(180, TimeUnit.SECONDS).callTimeout(180, TimeUnit.SECONDS).build()
        }

        private fun errorMessage(body: String): String? = runCatching {
            ((AppJson.parseToJsonElement(body).jsonObject["error"] as? JsonObject)?.get("message") as? JsonPrimitive)?.contentOrNull
        }.getOrNull()

        /** Checks the key with a tiny call (model list). */
        suspend fun verify(apiKey: String) = withContext(Dispatchers.IO) {
            val request = Request.Builder().url("$BASE/models").header("Authorization", "Bearer $apiKey").build()
            val status = try {
                http.newBuilder().callTimeout(15, TimeUnit.SECONDS).build().newCall(request).execute().use { it.code }
            } catch (e: IOException) {
                throw AIError.Network(e.localizedMessage ?: e.javaClass.simpleName)
            }
            if (status == 401) throw AIError.InvalidKey()
            if (status >= 400) throw AIError.Http(status, "Prüfung fehlgeschlagen")
        }

        private fun contextText(context: AIContext): String {
            var text = ""
            val d = context.plateDiameterCm
            if (d != null && d > 10) text += " Referenz: Der verwendete Teller hat etwa ${d.toInt()} cm Durchmesser."
            if (context.knownFoods.isNotEmpty()) {
                val list = context.knownFoods.take(15).joinToString("; ") { "${it.first} ${it.second.toInt()} g" }
                text += " Bekannte Portionen des Nutzers (verwende sie, wenn eine Zutat dazu passt und das Foto nichts anderes zeigt): $list."
            }
            return text
        }

        // ---- Parsing --------------------------------------------------------------------------------------------

        fun parseMeal(content: String): AIMealResult {
            val jsonText = extractJSON(content) ?: throw AIError.BadJSON()
            val root = runCatching { AppJson.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: throw AIError.BadJSON()

            val rawItems = (root["items"] as? JsonArray) ?: JsonArray(emptyList())
            val items = rawItems.mapNotNull { el ->
                val dict = el as? JsonObject ?: return@mapNotNull null
                val name = (dict["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val grams = number(dict["grams"]) ?: 100.0
                val per100 = nutrients(dict["per100g"] as? JsonObject ?: JsonObject(emptyMap()))
                AIItem(swissGerman(name), max(grams, 1.0), per100)
            }
            if (items.isEmpty()) throw AIError.BadJSON()
            val validated = NutritionValidator.validate(items)

            val confidence = min(max(number(root["confidence"]) ?: 0.6, 0.0), 1.0)
            val needs = (root["needsPortionInput"] as? JsonPrimitive)?.booleanOrNull ?: (confidence < 0.55)
            val name = (root["name"] as? JsonPrimitive)?.contentOrNull?.let(::swissGerman) ?: validated.items.firstOrNull()?.name ?: "Mahlzeit"

            return AIMealResult(
                name = name,
                mealType = MealType.ofAI((root["mealType"] as? JsonPrimitive)?.contentOrNull ?: "SNACK"),
                confidence = confidence,
                needsPortionInput = needs,
                items = validated.items,
                notes = swissGerman((root["notes"] as? JsonPrimitive)?.contentOrNull ?: ""),
                corrections = validated.corrections,
            )
        }

        private fun nutrients(dict: JsonObject): Nutrients {
            var n = Nutrients().edit { a -> for (k in NutrientKind.entries) a[k.ordinal] = max(number(dict[k.name]) ?: 0.0, 0.0) }
            if (n.calories == 0.0) n = n.with(NutrientKind.calories, n.caloriesFromMacros)
            return n
        }

        private fun number(value: JsonElement?): Double? {
            val p = value as? JsonPrimitive ?: return null
            if (p.isString) return p.content.replace(",", ".").toDoubleOrNull()
            return p.doubleOrNull
        }

        private fun extractJSON(content: String): String? {
            val t = content.trim()
            val first = t.indexOf('{')
            val last = t.lastIndexOf('}')
            if (first < 0 || last < 0 || first >= last) return null
            return t.substring(first, last + 1)
        }

        /** Swiss spelling: no ß. */
        private fun swissGerman(text: String) = text.replace("ß", "ss")
    }
}

private object Prompts {
    val schema = """
    Antworte AUSSCHLIESSLICH mit gültigem JSON ohne Markdown, genau in diesem Schema:
    {
      "name": string,
      "mealType": "BREAKFAST" | "LUNCH" | "DINNER" | "SNACK",
      "confidence": number,
      "needsPortionInput": boolean,
      "items": [
        {
          "name": string,
          "grams": number,
          "per100g": {
            "calories": number, "protein": number, "carbs": number, "fat": number,
            "fiber": number, "sugar": number, "saturatedFat": number,
            "sodium": number, "potassium": number,
            "vitaminA": number, "vitaminC": number, "vitaminD": number,
            "calcium": number, "iron": number,
            "magnesium": number, "phosphorus": number, "zinc": number, "selenium": number, "iodine": number,
            "copper": number, "manganese": number, "vitaminB1": number, "vitaminB2": number, "niacin": number,
            "vitaminB6": number, "vitaminB12": number, "folate": number, "vitaminE": number, "vitaminK": number,
            "caffeine": number, "cholesterol": number, "monounsaturatedFat": number, "polyunsaturatedFat": number
          }
        }
      ],
      "notes": string
    }
    Einheiten pro 100 g: calories in kcal; protein, carbs, fat, fiber, sugar, saturatedFat in g;
    sodium, potassium, calcium, iron in mg; vitaminA in µg RAE; vitaminC in mg; vitaminD in µg.
    magnesium, phosphorus, zinc, copper, manganese, vitaminB1, vitaminB2, niacin, vitaminB6, vitaminE, caffeine, cholesterol in mg;
    selenium, iodine, vitaminB12, folate, vitaminK in µg; monounsaturatedFat, polyunsaturatedFat in g.
    Die weiteren Werte (ab magnesium) nur setzen, wenn du sie für das Lebensmittel halbwegs kennst, sonst 0.
    """.trimIndent()

    val language = """
    SPRACHE (verbindlich): Schweizer Hochdeutsch. Alle Texte (name, items[].name, notes) auf Deutsch,
    NIEMALS den Buchstaben ß, immer "ss" (Grösse, heiss, Klösse). Keine englischen Lebensmittelbezeichnungen.
    Markennamen unverändert lassen.
    """.trimIndent()

    val photo = """
    Du bist ein Ernährungsexperte. Analysiere das Essen auf dem Foto.
    Zerlege zusammengesetzte Gerichte in die sichtbaren oder sehr wahrscheinlichen Hauptbestandteile
    (z. B. Spaghetti Bolognese → Spaghetti, Rindfleisch-Hackfleisch, Tomatensauce, Reibkäse). 2–8 Zutaten.
    Schätze für JEDE Zutat die verzehrte Menge in Gramm (essbarer Anteil, ohne Teller) und liefere ihre
    Nährwerte pro 100 g. Berücksichtige Öl, Sauce und Dressing, wenn erkennbar.
    "name" ist ein kurzer Gerichtname. "confidence" (0–1) beschreibt, wie sicher du bei Erkennung und Mengen bist.
    Setze needsPortionInput=true und confidence unter 0.55, wenn die Mengen unklar sind (Nudeln, Reis, unklarer Teller),
    schätze die Gramm trotzdem. "notes": ein kurzer Hinweis auf Annahmen (leer lassen, wenn nichts Besonderes).
    """.trimIndent() + "\n" + language + "\n" + schema

    val text = """
    Du bist ein Ernährungsexperte. Der Nutzer beschreibt eine Mahlzeit in Worten.
    Zerlege sie in Zutaten (1–8) mit realistischer Menge in Gramm für eine übliche Portion
    (oder die genannte Menge) und Nährwerten pro 100 g.
    Setze needsPortionInput=true, wenn die Menge unklar ist, und confidence entsprechend niedriger.
    """.trimIndent() + "\n" + language + "\n" + schema
}
