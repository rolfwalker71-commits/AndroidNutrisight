package ch.rolfwalker.nutrisight.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BasalMetabolicRateRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import ch.rolfwalker.nutrisight.core.Days
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.reflect.KClass

data class HealthProfile(val heightCm: Double? = null, val weightKg: Double? = null)
data class HealthWeightSample(val date: Long, val kg: Double)

/** Today's values (HealthKitManager.refreshToday). */
data class HealthToday(
    val activeKcal: Double = 0.0,
    val steps: Double = 0.0,
    val basalKcal: Double = 0.0,
    val restingHeartRate: Double? = null,
    val bodyFatPercent: Double? = null,
    val workoutsLast7Days: Int = 0,
    val lastSleepHours: Double? = null,
)

/** Reading from Health Connect (the reading part of HealthKitManager.swift). Every query fails soft (missing permission → 0/null). */
internal object HealthReader {
    private fun startOfDay(d: LocalDate): Instant = d.atStartOfDay(ZoneId.systemDefault()).toInstant()

    private suspend fun <T : Record> latest(client: HealthConnectClient, type: KClass<T>, years: Long = 10): T? = runCatching {
        val now = Instant.now()
        client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(now.minusSeconds(years * 365 * 86_400), now.plusSeconds(60)),
            ascendingOrder = false, pageSize = 1)).records.firstOrNull()
    }.getOrNull()

    private suspend fun <T : Record> all(client: HealthConnectClient, type: KClass<T>, start: Instant, end: Instant): List<T> {
        val out = mutableListOf<T>()
        var token: String? = null
        do {
            val response = client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(start, end), ascendingOrder = true, pageSize = 1000, pageToken = token))
            out += response.records
            token = response.pageToken
        } while (!token.isNullOrEmpty())
        return out
    }

    suspend fun profile(context: Context): HealthProfile {
        val client = HealthConnect.client(context) ?: return HealthProfile()
        val height = latest(client, HeightRecord::class)?.height?.inMeters?.times(100)
        val weight = latest(client, WeightRecord::class)?.weight?.inKilograms
        return HealthProfile(height, weight)
    }

    /** Weights of the last [days] days, oldest first, without those this app wrote itself. */
    suspend fun weightSamples(context: Context, days: Int): List<HealthWeightSample> {
        val client = HealthConnect.client(context) ?: return emptyList()
        val now = Instant.now()
        return runCatching { all(client, WeightRecord::class, now.minusSeconds(days * 86_400L), now.plusSeconds(60)) }.getOrDefault(emptyList())
            .filter { it.metadata.dataOrigin.packageName != context.packageName }
            .map { HealthWeightSample(it.time.toEpochMilli(), it.weight.inKilograms) }
    }

    suspend fun activeKcal(context: Context, day: LocalDate): Double {
        val client = HealthConnect.client(context) ?: return 0.0
        val start = startOfDay(day)
        val end = minOf(startOfDay(day.plusDays(1)), Instant.now())
        if (!end.isAfter(start)) return 0.0
        return runCatching {
            client.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), TimeRangeFilter.between(start, end)))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
        }.getOrNull() ?: 0.0
    }

    suspend fun today(context: Context): HealthToday {
        val client = HealthConnect.client(context) ?: return HealthToday()
        val start = startOfDay(LocalDate.now())
        val now = Instant.now()
        val range = TimeRangeFilter.between(start, now)
        val active = runCatching {
            client.aggregate(AggregateRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), range))[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
        }.getOrNull() ?: 0.0
        val steps = runCatching {
            client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), range))[StepsRecord.COUNT_TOTAL]?.toDouble()
        }.getOrNull() ?: 0.0
        val basal = runCatching {
            client.aggregate(AggregateRequest(setOf(BasalMetabolicRateRecord.BASAL_CALORIES_TOTAL), range))[BasalMetabolicRateRecord.BASAL_CALORIES_TOTAL]?.inKilocalories
        }.getOrNull() ?: 0.0
        val resting = latest(client, RestingHeartRateRecord::class, 1)?.beatsPerMinute?.toDouble()
        val fat = latest(client, BodyFatRecord::class)?.percentage?.value
        val workouts = runCatching { all(client, ExerciseSessionRecord::class, now.minusSeconds(7 * 86_400L), now).size }.getOrDefault(0)
        val sleep = sleepHours(context, 1)[LocalDate.now()]
        return HealthToday(active, steps, basal, resting, fat, workouts, sleep)
    }

    /** Hours asleep per night, keyed by the day one woke up (HealthKitManager.sleepHours). */
    suspend fun sleepHours(context: Context, days: Int): Map<LocalDate, Double> {
        val client = HealthConnect.client(context) ?: return emptyMap()
        val now = Instant.now()
        val sessions = runCatching { all(client, SleepSessionRecord::class, now.minusSeconds((days + 1) * 86_400L), now) }.getOrDefault(emptyList())
        val asleep = setOf(SleepSessionRecord.STAGE_TYPE_SLEEPING, SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_DEEP, SleepSessionRecord.STAGE_TYPE_REM)
        val perDay = mutableMapOf<LocalDate, Double>()
        for (s in sessions) {
            val day = Days.of(s.endTime.toEpochMilli())
            val ms = if (s.stages.isEmpty()) s.endTime.toEpochMilli() - s.startTime.toEpochMilli()
            else s.stages.filter { it.stage in asleep }.sumOf { it.endTime.toEpochMilli() - it.startTime.toEpochMilli() }
            perDay[day] = (perDay[day] ?: 0.0) + ms / 3_600_000.0
        }
        return perDay
    }
}
