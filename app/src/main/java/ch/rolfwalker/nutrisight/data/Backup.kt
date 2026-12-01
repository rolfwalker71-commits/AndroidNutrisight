package ch.rolfwalker.nutrisight.data

import android.content.Context
import android.util.Base64
import ch.rolfwalker.nutrisight.core.AppData
import ch.rolfwalker.nutrisight.core.AppJson
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.core.FoodMemory
import ch.rolfwalker.nutrisight.core.L
import ch.rolfwalker.nutrisight.core.Meal
import ch.rolfwalker.nutrisight.core.MealItem
import ch.rolfwalker.nutrisight.core.MealSource
import ch.rolfwalker.nutrisight.core.MealType
import ch.rolfwalker.nutrisight.core.Nutrients
import ch.rolfwalker.nutrisight.core.PRIMARY_PERSON
import ch.rolfwalker.nutrisight.core.Person
import ch.rolfwalker.nutrisight.core.Settings
import ch.rolfwalker.nutrisight.core.SettingsData
import ch.rolfwalker.nutrisight.core.Store
import ch.rolfwalker.nutrisight.core.WaterEntry
import ch.rolfwalker.nutrisight.core.WeightEntry
import ch.rolfwalker.nutrisight.core.newId
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** ISO-8601 date like Foundation's `.iso8601` strategy: "2026-12-01T10:15:00Z" (UTC, no fraction). Value = epoch ms. */
object IsoDateSerializer : KSerializer<Long> {
    private val out = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("IsoDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeString(format(value))
    override fun deserialize(decoder: Decoder): Long = parse(decoder.decodeString())

    fun format(epochMs: Long): String = out.format(Instant.ofEpochMilli(epochMs))
    fun parse(text: String): Long = runCatching { Instant.parse(text).toEpochMilli() }
        .getOrElse { OffsetDateTime.parse(text).toInstant().toEpochMilli() }
}

/**
 * Backup file, field for field the iOS `BackupFile` (BackupService.swift), so backups can be exchanged between
 * iPhone and Android. Format 1 had only [settings], newer ones [people].
 */
@Serializable
data class BackupFile(
    val format: String? = null,
    val version: Int = 1,
    @Serializable(with = IsoDateSerializer::class) val exportedAt: Long = 0,
    val settings: SettingsData? = null,
    val people: List<Person>? = null,
    val memory: List<MemoryDTO>? = null,
    val meals: List<MealDTO> = emptyList(),
    val weights: List<WeightDTO> = emptyList(),
    val water: List<WaterDTO> = emptyList(),
) {
    @Serializable
    data class ItemDTO(val id: String, val name: String, val grams: Double, val per100g: Nutrients, val sortIndex: Int)

    @Serializable
    data class MealDTO(
        val id: String,
        val name: String,
        @Serializable(with = IsoDateSerializer::class) val date: Long,
        val mealType: String,
        val source: String,
        val note: String,
        val isFavorite: Boolean,
        val confidence: Double? = null,
        val aiNotes: String,
        /** JPEG as base64 (Swift `Data`). */
        val photo: String? = null,
        val items: List<ItemDTO>,
        val personID: String? = null,
    )

    @Serializable
    data class MemoryDTO(
        val key: String,
        val name: String,
        val typicalGrams: Double,
        val per100g: Nutrients,
        val hasVerifiedNutrients: Boolean,
        val useCount: Int,
        @Serializable(with = IsoDateSerializer::class) val updatedAt: Long,
    )

    @Serializable
    data class WeightDTO(val id: String, @Serializable(with = IsoDateSerializer::class) val date: Long, val kg: Double, val fromHealth: Boolean, val personID: String? = null)

    @Serializable
    data class WaterDTO(val id: String, @Serializable(with = IsoDateSerializer::class) val date: Long, val ml: Double, val personID: String? = null)
}

data class RestoreSummary(val meals: Int = 0, val weights: Int = 0, val water: Int = 0, val skipped: Int = 0) {
    val message: String
        get() = L("%d Mahlzeiten, %d Gewichte und %d Wassereinträge übernommen. %d waren schon vorhanden.", meals, weights, water, skipped)
}

class BackupException(message: String) : Exception(message)

/** Backup and restore of all data as a JSON file (BackupService.swift). */
object Backup {
    const val FORMAT = "nutrisight-backup"
    const val CURRENT_VERSION = 3

    // ---- Export ---------------------------------------------------------------------------------------------------

    /** Snapshot of the data (call on the main thread; photos are read from disk). */
    fun make(includePhotos: Boolean, data: AppData = Store.data, settings: SettingsData = Settings.data): BackupFile =
        BackupFile(
            format = FORMAT,
            version = CURRENT_VERSION,
            exportedAt = System.currentTimeMillis(),
            settings = null,
            people = listOf(Person(id = PRIMARY_PERSON, settings = settings)),
            memory = data.memory.map {
                BackupFile.MemoryDTO(it.key, it.name, it.typicalGrams, it.per100g, it.hasVerifiedNutrients, it.useCount, it.updatedAt)
            },
            meals = data.meals.sortedBy { it.date }.map { m ->
                BackupFile.MealDTO(
                    id = m.id, name = m.name, date = m.date, mealType = m.mealType.name, source = m.source.name, note = m.note,
                    isFavorite = m.isFavorite, confidence = m.confidence, aiNotes = m.aiNotes,
                    photo = if (includePhotos && m.hasPhoto) Store.photoBytes(m.id)?.let { Base64.encodeToString(it, Base64.NO_WRAP) } else null,
                    items = m.sortedItems.map { BackupFile.ItemDTO(it.id, it.name, it.grams, it.per100g, it.sortIndex) },
                    personID = m.personID,
                )
            },
            weights = data.weights.sortedBy { it.date }.map { BackupFile.WeightDTO(it.id, it.date, it.kg, it.fromHealth, it.personID) },
            water = data.water.sortedBy { it.date }.map { BackupFile.WaterDTO(it.id, it.date, it.ml, it.personID) },
        )

    /** JSON like Foundation's JSONEncoder with `.iso8601` dates and `.sortedKeys`. */
    fun encode(file: BackupFile): String = SwiftJson.print(AppJson.encodeToJsonElement(BackupFile.serializer(), file))

    fun decode(bytes: ByteArray): BackupFile = decode(bytes.toString(Charsets.UTF_8))

    fun decode(text: String): BackupFile {
        val file = runCatching { AppJson.decodeFromString(BackupFile.serializer(), text.removePrefix("﻿")) }.getOrNull()
            ?: throw BackupException(L("Die Datei konnte nicht gelesen werden."))
        if (file.format == null) throw BackupException(L("Die Datei konnte nicht gelesen werden."))
        if (file.format != FORMAT) throw BackupException(L("Das ist keine NutriSight-Sicherung."))
        if (file.version > CURRENT_VERSION) throw BackupException(L("Die Sicherung stammt aus einer neueren App-Version (Format %d). Bitte die App aktualisieren.", file.version))
        return file
    }

    /** Writes a backup into the share cache and returns the file. */
    fun writeExportFile(context: Context, includePhotos: Boolean): File {
        val file = FileShare.dir(context).resolve("NutriSight-Backup-${Fmt.fileDate()}.json")
        file.writeText(encode(make(includePhotos)))
        return file
    }

    // ---- Restore --------------------------------------------------------------------------------------------------

    /**
     * [replace]: deletes meals, weights, water and memory first (and takes over the settings). Otherwise only entries
     * that do not exist yet (by id) are added. Call on the main thread.
     */
    fun restore(file: BackupFile, replace: Boolean): RestoreSummary {
        val current = Store.data
        if (replace) current.meals.forEach { if (it.hasPhoto) Store.photoFile(it.id).delete() }
        val base = if (replace) current.copy(meals = emptyList(), weights = emptyList(), water = emptyList(), memory = emptyList()) else current
        val mealIds = base.meals.map { it.id }.toHashSet()
        val weightIds = base.weights.map { it.id }.toHashSet()
        val waterIds = base.water.map { it.id }.toHashSet()
        val memoryKeys = base.memory.map { it.key }.toHashSet()
        var meals = 0; var weights = 0; var water = 0; var skipped = 0

        val newMemory = (file.memory ?: emptyList()).filter { it.key !in memoryKeys }.map {
            FoodMemory(id = newId(), key = it.key, name = it.name, typicalGrams = it.typicalGrams, per100g = it.per100g,
                hasVerifiedNutrients = it.hasVerifiedNutrients, useCount = it.useCount, updatedAt = it.updatedAt)
        }
        val newMeals = mutableListOf<Meal>()
        for (dto in file.meals) {
            val id = dto.id.uppercase()
            if (id in mealIds) { skipped++; continue }
            mealIds += id
            val photo = dto.photo?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            if (photo != null) Store.writePhoto(id, photo)
            newMeals += Meal(
                id = id, name = dto.name, date = dto.date, mealType = MealType.of(dto.mealType), source = MealSource.of(dto.source),
                note = dto.note, isFavorite = dto.isFavorite, personID = dto.personID?.uppercase() ?: PRIMARY_PERSON,
                confidence = dto.confidence, aiNotes = dto.aiNotes, hasPhoto = photo != null,
                items = dto.items.map { MealItem(id = it.id.uppercase(), name = it.name, grams = it.grams, per100g = it.per100g, sortIndex = it.sortIndex) },
            )
            meals++
        }
        val newWeights = mutableListOf<WeightEntry>()
        for (dto in file.weights) {
            val id = dto.id.uppercase()
            if (id in weightIds) { skipped++; continue }
            weightIds += id
            newWeights += WeightEntry(id = id, date = dto.date, kg = dto.kg, fromHealth = dto.fromHealth, personID = dto.personID?.uppercase() ?: PRIMARY_PERSON)
            weights++
        }
        val newWater = mutableListOf<WaterEntry>()
        for (dto in file.water) {
            val id = dto.id.uppercase()
            if (id in waterIds) { skipped++; continue }
            waterIds += id
            newWater += WaterEntry(id = id, date = dto.date, ml = dto.ml, personID = dto.personID?.uppercase() ?: PRIMARY_PERSON)
            water++
        }
        Store.replaceAll(base.copy(
            meals = base.meals + newMeals, weights = base.weights + newWeights, water = base.water + newWater,
            memory = base.memory + newMemory,
        ))
        // Restored entries are not written to Health Connect, removed ones not deleted there (like iOS).
        ch.rolfwalker.nutrisight.health.HealthWriter.markAllWritten(ch.rolfwalker.nutrisight.NutriSightApp.context)

        if (replace) {
            val restored = file.people?.let { p -> p.firstOrNull { it.id.equals(PRIMARY_PERSON, true) } ?: p.firstOrNull() }?.settings
                ?: file.settings
            if (restored != null) {
                // Health Connect permissions belong to this device: keep its health switches.
                val local = Settings.data
                Settings.replace(restored.copy(
                    healthReadEnabled = local.healthReadEnabled, healthWriteEnabled = local.healthWriteEnabled,
                    preferLocalText = false,
                ))
            }
        }
        return RestoreSummary(meals, weights, water, skipped)
    }
}

/** Serializes JSON the way Foundation's JSONEncoder does with `.sortedKeys` (compact, escaped slashes, integral doubles without ".0"). */
internal object SwiftJson {
    fun print(e: JsonElement): String = StringBuilder().also { write(it, e) }.toString()

    private fun write(sb: StringBuilder, e: JsonElement) {
        when (e) {
            is JsonObject -> {
                sb.append('{')
                e.entries.filter { it.value !is JsonNull }.sortedBy { it.key }.forEachIndexed { i, (k, v) ->
                    if (i > 0) sb.append(',')
                    string(sb, k); sb.append(':'); write(sb, v)
                }
                sb.append('}')
            }
            is JsonArray -> {
                sb.append('[')
                e.forEachIndexed { i, v -> if (i > 0) sb.append(','); write(sb, v) }
                sb.append(']')
            }
            is JsonNull -> sb.append("null")
            is JsonPrimitive -> when {
                e.isString -> string(sb, e.content)
                else -> sb.append(number(e.content))
            }
        }
    }

    private fun number(raw: String): String {
        if (raw == "true" || raw == "false") return raw
        if (raw.endsWith(".0") && !raw.contains('E')) return raw.dropLast(2)
        if (raw.contains('E')) return runCatching { BigDecimal(raw).stripTrailingZeros().toPlainString() }.getOrDefault(raw)
        return raw
    }

    private fun string(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '/' -> sb.append("\\/")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            '\b' -> sb.append("\\b")
            '\u000C' -> sb.append("\\f")
            else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
        }
        sb.append('"')
    }
}
