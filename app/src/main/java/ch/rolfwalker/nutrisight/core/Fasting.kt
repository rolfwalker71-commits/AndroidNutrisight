package ch.rolfwalker.nutrisight.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Intermittent fasting state: first the fasting phase, then the eating window (FastingState.swift). Times in epoch ms. */
@Serializable
data class FastingState(val phase: Phase, val start: Long, val end: Long, val goalHours: Int) {
    @Serializable
    enum class Phase { @SerialName("fasting") fasting, @SerialName("eating") eating }

    fun progress(now: Long): Double {
        val total = (end - start).toDouble()
        if (total <= 0) return 1.0
        return ((now - start) / total).coerceIn(0.0, 1.0)
    }

    fun remaining(now: Long): Long = maxOf(0, end - now)
    fun elapsed(now: Long): Long = maxOf(0, now - start)
    fun isOver(now: Long): Boolean = now >= end
}

/** Pure transition rules (FastingEngine). */
object FastingEngine {
    val allowedGoals = listOf(12, 14, 16, 18, 20)
    const val HOUR = 3_600_000L

    fun begin(start: Long, goalHours: Int) = FastingState(FastingState.Phase.fasting, start, start + goalHours * HOUR, goalHours)

    /** Ends the fasting phase and opens the eating window (24 h minus the goal). */
    fun finishFast(state: FastingState, end: Long): Pair<Boolean, FastingState> {
        val windowHours = maxOf(1, 24 - state.goalHours)
        val completed = (end - state.start) >= state.goalHours * HOUR * 0.98
        return completed to FastingState(FastingState.Phase.eating, end, end + windowHours * HOUR, state.goalHours)
    }

    /** Duration as hh:mm (no seconds), e.g. "09:59". */
    fun clock(intervalMs: Long): String {
        val minutes = maxOf(0, ceil(intervalMs / 60_000.0).toInt())
        return "%02d:%02d".format(minutes / 60, minutes % 60)
    }

    fun durationText(intervalMs: Long): String {
        val minutes = (intervalMs / 60_000.0).roundToInt()
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "$h h ${"%02d".format(m)} min" else "$m min"
    }
}

/** Fixed daily plan: eating window from a time of day, then fasting until the next window (FastingPlan). */
data class FastingPlan(val goalHours: Int, val windowStartMinutes: Int) {
    val windowHours: Int get() = maxOf(1, 24 - goalHours)
    val windowEndMinutes: Int get() = (windowStartMinutes + windowHours * 60) % 1440
    val windowText: String get() = "${Fmt.clock(windowStartMinutes)}–${Fmt.clock(windowEndMinutes)}"
    val fastStartText: String get() = Fmt.clock(windowEndMinutes)

    private fun at(minutes: Int, day: LocalDate) = Days.at(day, (minutes / 60) % 24, minutes % 60)

    fun lastWindowEnd(now: Long): Long {
        val day = Days.of(now)
        val today = at(windowEndMinutes, day)
        return if (today <= now) today else at(windowEndMinutes, day.minusDays(1))
    }

    fun nextWindowStart(now: Long): Long {
        val day = Days.of(now)
        val today = at(windowStartMinutes, day)
        return if (today > now) today else at(windowStartMinutes, day.plusDays(1))
    }

    fun isEatingWindow(now: Long): Boolean {
        val day = Days.of(now)
        val start = at(windowStartMinutes, day)
        val startToday = if (start <= now) start else at(windowStartMinutes, day.minusDays(1))
        return now < startToday + windowHours * FastingEngine.HOUR
    }

    companion object {
        fun fromSettings(d: SettingsData = Settings.data) = FastingPlan(d.fastingGoalHours, d.fastingWindowStartMinutes)
    }
}

/** Rough stages while fasting (orientation only, no medical statement). */
data class FastingMilestone(val hours: Int, val title: String, val text: String) {
    companion object {
        val all = listOf(
            FastingMilestone(4, "Verdauung", "Die letzte Mahlzeit ist grösstenteils verarbeitet."),
            FastingMilestone(8, "Ruhephase", "Der Körper stellt sich auf die Pause zwischen den Mahlzeiten ein."),
            FastingMilestone(12, "Halbzeit", "Zwölf Stunden ohne Essen: ein solides Fundament für den Rest."),
            FastingMilestone(16, "Klassisches Ziel", "16 Stunden sind geschafft – das übliche Ziel beim Intervallfasten."),
            FastingMilestone(18, "Verlängert", "Eine längere Phase. Achte auf ausreichend Wasser und Wohlbefinden."),
        )

        fun stageTitle(elapsedHours: Double): String = reached(elapsedHours).lastOrNull()?.title ?: "Anfangsphase"
        fun reached(elapsedHours: Double) = all.filter { it.hours <= elapsedHours }
        fun next(elapsedHours: Double) = all.firstOrNull { it.hours > elapsedHours }
    }
}

/** The running fasting state (FastingStore). Compose state, persisted in SharedPreferences (also read by widgets). */
object FastingStore {
    private const val KEY = "fasting.$PRIMARY_PERSON"
    private lateinit var prefs: SharedPreferences

    var state by mutableStateOf<FastingState?>(null)
        private set

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("fasting", Context.MODE_PRIVATE)
        state = prefs.getString(KEY, null)?.let { runCatching { AppJson.decodeFromString(FastingState.serializer(), it) }.getOrNull() }
    }

    fun save(new: FastingState?) {
        state = new
        prefs.edit().apply {
            if (new == null) remove(KEY) else putString(KEY, AppJson.encodeToString(FastingState.serializer(), new))
        }.apply()
    }
}
